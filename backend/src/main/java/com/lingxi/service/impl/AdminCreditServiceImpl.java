package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.MoneyUtil;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.AdminCreditAdjustRequest;
import com.lingxi.entity.SysUser;
import com.lingxi.entity.UserSubscription;
import com.lingxi.entity.WalletAccount;
import com.lingxi.entity.WalletTransaction;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.mapper.UserSubscriptionMapper;
import com.lingxi.mapper.WalletAccountMapper;
import com.lingxi.mapper.WalletTransactionMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.AdminCreditService;
import com.lingxi.service.WalletService;
import com.lingxi.vo.AdminCreditVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 管理端积分查询与调整实现。
 *
 * <p>只读查询与用户端共用钱包表；调整动作复用 {@link WalletService} 的账本方法，
 * 保证余额变更与流水写入在同一事务内完成，并通过业务幂等键防止重复入账。</p>
 */
@Service
@RequiredArgsConstructor
public class AdminCreditServiceImpl implements AdminCreditService {

    /** 单页最大条数，与全局分页上限保持一致 */
    private static final int MAX_PAGE_SIZE = 100;

    /** 关键字命中用户时最多取 200 个 ID，避免 IN 条件过长 */
    private static final int MAX_USER_FILTER = 200;

    /** 流水类型全集，用于筛选参数校验 */
    private static final Set<String> TYPES = new HashSet<>(Arrays.asList(
            "RECHARGE", "CONSUME", "REWARD", "ADJUST", "REFUND", "FREEZE", "UNFREEZE"));

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final WalletAccountMapper walletAccountMapper;
    private final WalletTransactionMapper walletTransactionMapper;
    private final SysUserMapper sysUserMapper;
    private final UserSubscriptionMapper userSubscriptionMapper;
    private final WalletService walletService;

    @Override
    @Transactional(readOnly = true)
    public AdminCreditVO summary(int page, int size, String keyword, String type) {
        requireAdmin();

        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        String likeKeyword = StringUtils.hasText(keyword) ? escapeLike(keyword.trim()) : null;
        // null 表示不过滤，空列表表示关键字未命中任何用户
        List<Long> keywordUserIds = likeKeyword == null ? null : findUserIds(likeKeyword);
        String typeFilter = normalizeFilter(type);
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();

        Page<WalletAccount> accountPage = walletAccountMapper.selectPage(
                new Page<>(current, pageSize), accountWrapper(keywordUserIds));
        List<WalletAccount> accountRows = accountPage.getRecords();
        Map<Long, SysUser> accountUsers = loadUsers(accountRows.stream()
                .map(WalletAccount::getUserId).collect(Collectors.toList()));
        Map<Long, String> plans = loadPlans(accountRows.stream()
                .map(WalletAccount::getUserId).collect(Collectors.toList()));
        Map<Long, Monthly> monthly = loadMonthly(accountRows.stream()
                .map(WalletAccount::getUserId).collect(Collectors.toList()), monthStart);

        AdminCreditVO.Paged<AdminCreditVO.Account> accounts = new AdminCreditVO.Paged<>();
        accounts.setList(accountRows.stream()
                .map(account -> toAccount(account, accountUsers.get(account.getUserId()),
                        plans.get(account.getUserId()), monthly.get(account.getUserId())))
                .collect(Collectors.toList()));
        accounts.setTotal(accountPage.getTotal());
        accounts.setPage(current);
        accounts.setSize(pageSize);

        Page<WalletTransaction> transactionPage = walletTransactionMapper.selectPage(
                new Page<>(current, pageSize), transactionWrapper(typeFilter, likeKeyword, keywordUserIds));
        List<WalletTransaction> transactionRows = transactionPage.getRecords();
        Map<Long, SysUser> transactionUsers = loadUsers(transactionRows.stream()
                .map(WalletTransaction::getUserId).collect(Collectors.toList()));

        AdminCreditVO.Paged<AdminCreditVO.Transaction> transactions = new AdminCreditVO.Paged<>();
        transactions.setList(transactionRows.stream()
                .map(transaction -> toTransaction(transaction, transactionUsers.get(transaction.getUserId())))
                .collect(Collectors.toList()));
        transactions.setTotal(transactionPage.getTotal());
        transactions.setPage(current);
        transactions.setSize(pageSize);

        AdminCreditVO vo = new AdminCreditVO();
        vo.setAccounts(accounts);
        vo.setTransactions(transactions);
        vo.setStats(buildStats(monthStart));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminCreditVO.Transaction adjust(AdminCreditAdjustRequest request) {
        requireAdmin();
        if (request == null || request.getUserId() == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        SysUser target = sysUserMapper.selectById(request.getUserId());
        if (target == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        String direction = request.getDirection() == null
                ? "" : request.getDirection().trim().toUpperCase(Locale.ROOT);
        boolean add = "ADD".equals(direction);
        if (!add && !"DEDUCT".equals(direction)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        BigDecimal amount = MoneyUtil.normalize(request.getAmount());
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }

        String admin = SecurityUtils.getLoginUser().getUsername();
        String adminName = StringUtils.hasText(admin) ? admin : "管理员";
        String remark = StringUtils.hasText(request.getRemark()) ? request.getRemark().trim() : "";
        if (remark.length() > 100) {
            remark = remark.substring(0, 100);
        }
        String note = "管理员调整（" + adminName + "）" + (remark.isEmpty() ? "" : "：" + remark);
        String bizNo = buildBizNo(request.getRequestId());

        walletService.ensureAccount(target.getId());
        if (add) {
            walletService.credit(target.getId(), amount, "ADJUST", note, bizNo);
        } else {
            walletService.debit(target.getId(), amount, "ADJUST", note, bizNo);
        }

        WalletTransaction record = walletTransactionMapper.selectOne(new LambdaQueryWrapper<WalletTransaction>()
                .eq(WalletTransaction::getBizNo, bizNo).last("LIMIT 1"));
        if (record != null) {
            return toTransaction(record, target);
        }
        // 幂等重放时 WalletService 不新增流水，按当前余额构造回执
        AdminCreditVO.Transaction vo = new AdminCreditVO.Transaction();
        vo.setTime(LocalDateTime.now().format(TIME_FORMATTER));
        vo.setUser(displayName(target));
        vo.setUsername(target.getUsername());
        vo.setType("ADJUST");
        vo.setAmount(add ? amount : amount.negate());
        WalletAccount account = walletAccountMapper.selectByUserId(target.getId());
        vo.setBalance(account == null || account.getBalance() == null ? BigDecimal.ZERO : account.getBalance());
        vo.setNote(note);
        vo.setOperator(adminName);
        return vo;
    }

    private AdminCreditVO.Stats buildStats(LocalDateTime monthStart) {
        Map<String, Object> overview = walletAccountMapper.selectCreditOverview();
        Map<String, Object> monthly = walletTransactionMapper.selectMonthlySummary(monthStart);
        AdminCreditVO.Stats stats = new AdminCreditVO.Stats();
        stats.setTotalCredits(decimal(overview, "totalCredits"));
        stats.setParticipants(number(overview, "participants"));
        stats.setMonthGained(decimal(monthly, "monthGained"));
        stats.setMonthConsumed(decimal(monthly, "monthConsumed"));
        return stats;
    }

    private LambdaQueryWrapper<WalletAccount> accountWrapper(List<Long> keywordUserIds) {
        LambdaQueryWrapper<WalletAccount> wrapper = new LambdaQueryWrapper<>();
        if (keywordUserIds != null) {
            if (keywordUserIds.isEmpty()) {
                wrapper.eq(WalletAccount::getUserId, -1L);
            } else {
                wrapper.in(WalletAccount::getUserId, keywordUserIds);
            }
        }
        return wrapper.orderByDesc(WalletAccount::getId);
    }

    private LambdaQueryWrapper<WalletTransaction> transactionWrapper(String type, String likeKeyword,
                                                                    List<Long> keywordUserIds) {
        LambdaQueryWrapper<WalletTransaction> wrapper = new LambdaQueryWrapper<WalletTransaction>()
                .eq(type != null, WalletTransaction::getType, type);
        if (likeKeyword != null) {
            wrapper.and(inner -> {
                inner.like(WalletTransaction::getNote, likeKeyword);
                if (keywordUserIds != null && !keywordUserIds.isEmpty()) {
                    inner.or().in(WalletTransaction::getUserId, keywordUserIds);
                }
            });
        }
        return wrapper.orderByDesc(WalletTransaction::getId);
    }

    private List<Long> findUserIds(String likeKeyword) {
        List<SysUser> users = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getId)
                .and(wrapper -> wrapper
                        .like(SysUser::getUsername, likeKeyword)
                        .or()
                        .like(SysUser::getNickname, likeKeyword))
                .orderByAsc(SysUser::getId)
                .last("LIMIT " + MAX_USER_FILTER));
        return users.stream().map(SysUser::getId).collect(Collectors.toList());
    }

    private Map<Long, SysUser> loadUsers(Collection<Long> ids) {
        List<Long> userIds = ids.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return sysUserMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, user -> user, (left, right) -> left));
    }

    private Map<Long, String> loadPlans(Collection<Long> ids) {
        List<Long> userIds = ids.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<UserSubscription> subscriptions = userSubscriptionMapper.selectList(
                new LambdaQueryWrapper<UserSubscription>()
                        .select(UserSubscription::getUserId, UserSubscription::getPlanName)
                        .in(UserSubscription::getUserId, userIds)
                        .eq(UserSubscription::getStatus, "ACTIVE")
                        .eq(UserSubscription::getActiveFlag, 1));
        return subscriptions.stream().collect(Collectors.toMap(
                UserSubscription::getUserId,
                subscription -> StringUtils.hasText(subscription.getPlanName()) ? subscription.getPlanName() : "免费版",
                (left, right) -> left));
    }

    private Map<Long, Monthly> loadMonthly(Collection<Long> ids, LocalDateTime monthStart) {
        List<Long> userIds = ids.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<WalletTransaction> rows = walletTransactionMapper.selectList(new LambdaQueryWrapper<WalletTransaction>()
                .select(WalletTransaction::getId, WalletTransaction::getUserId,
                        WalletTransaction::getAmount, WalletTransaction::getCreatedAt)
                .in(WalletTransaction::getUserId, userIds)
                .ge(WalletTransaction::getCreatedAt, monthStart)
                .orderByDesc(WalletTransaction::getId));
        Map<Long, Monthly> result = new HashMap<>();
        for (WalletTransaction row : rows) {
            Monthly monthly = result.computeIfAbsent(row.getUserId(), key -> new Monthly());
            BigDecimal amount = row.getAmount() == null ? BigDecimal.ZERO : row.getAmount();
            if (amount.signum() > 0) {
                monthly.gained = monthly.gained.add(amount);
            } else if (amount.signum() < 0) {
                monthly.consumed = monthly.consumed.add(amount.negate());
            }
            if (monthly.lastChange == null && row.getCreatedAt() != null) {
                monthly.lastChange = row.getCreatedAt().format(TIME_FORMATTER);
            }
        }
        return result;
    }

    private AdminCreditVO.Account toAccount(WalletAccount account, SysUser user, String plan, Monthly monthly) {
        AdminCreditVO.Account vo = new AdminCreditVO.Account();
        vo.setUserId(account.getUserId());
        vo.setUsername(user == null ? null : user.getUsername());
        vo.setNickname(user == null ? "用户 -" : displayName(user));
        vo.setPlan(StringUtils.hasText(plan) ? plan : "免费版");
        vo.setBalance(account.getBalance() == null ? BigDecimal.ZERO : account.getBalance());
        if (monthly != null) {
            vo.setGained(monthly.gained);
            vo.setConsumed(monthly.consumed);
            vo.setLastChange(monthly.lastChange == null ? "—" : monthly.lastChange);
        } else {
            vo.setLastChange("—");
        }
        return vo;
    }

    private AdminCreditVO.Transaction toTransaction(WalletTransaction transaction, SysUser user) {
        AdminCreditVO.Transaction vo = new AdminCreditVO.Transaction();
        vo.setId(transaction.getId());
        vo.setTime(transaction.getCreatedAt() == null
                ? "—" : transaction.getCreatedAt().format(TIME_FORMATTER));
        vo.setUsername(user == null ? null : user.getUsername());
        vo.setNickname(user == null ? "用户 -" : displayName(user));
        vo.setUser(vo.getNickname());
        vo.setType(transaction.getType());
        vo.setAmount(transaction.getAmount() == null ? BigDecimal.ZERO : transaction.getAmount());
        vo.setBalance(transaction.getBalance() == null ? BigDecimal.ZERO : transaction.getBalance());
        vo.setNote(transaction.getNote());
        vo.setOperator(operatorOf(transaction));
        return vo;
    }

    private String operatorOf(WalletTransaction transaction) {
        String note = transaction.getNote();
        if ("ADJUST".equals(transaction.getType()) && StringUtils.hasText(note)) {
            int start = note.indexOf('（');
            int end = note.indexOf('）');
            if (start >= 0 && end > start + 1) {
                return note.substring(start + 1, end);
            }
        }
        return "系统";
    }

    private String displayName(SysUser user) {
        return StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername();
    }

    private String buildBizNo(String requestId) {
        String suffix = StringUtils.hasText(requestId)
                ? requestId.replaceAll("[^A-Za-z0-9_-]", "") : "";
        if (suffix.length() > 50) {
            suffix = suffix.substring(0, 50);
        }
        if (suffix.isEmpty()) {
            suffix = UUID.randomUUID().toString().replace("-", "");
        }
        return "ADJUST-" + suffix;
    }

    private BigDecimal decimal(Map<String, Object> row, String key) {
        if (row == null) {
            return BigDecimal.ZERO;
        }
        Object value = row.get(key);
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(value.toString());
    }

    private long number(Map<String, Object> row, String key) {
        if (row == null) {
            return 0L;
        }
        Object value = row.get(key);
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    /**
     * 转义 LIKE 通配符，避免 "%" 或 "_" 退化为全表匹配。
     */
    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private String normalizeFilter(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(normalized)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return normalized;
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }

    /**
     * 单用户本月收支与最近变动，由已分页账户的流水聚合而来。
     */
    private static class Monthly {
        private BigDecimal gained = BigDecimal.ZERO;
        private BigDecimal consumed = BigDecimal.ZERO;
        private String lastChange;
    }
}

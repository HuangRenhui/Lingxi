package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.entity.ReferralRelation;
import com.lingxi.entity.ReferralRule;
import com.lingxi.entity.ReferralWithdrawal;
import com.lingxi.entity.SysUser;
import com.lingxi.mapper.ReferralRelationMapper;
import com.lingxi.mapper.ReferralRuleMapper;
import com.lingxi.mapper.ReferralWithdrawalMapper;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.service.ReferralService;
import com.lingxi.service.WalletService;
import com.lingxi.vo.ReferralOverviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 推荐关系与收益实现。
 *
 * <p>邀请人奖励先记为「待提现」，由用户端提现接口统一入钱包；
 * 被邀请人奖励在首充时直接入钱包。两类奖励使用不同幂等键。</p>
 */
@Service
@RequiredArgsConstructor
public class ReferralServiceImpl implements ReferralService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final long INVITEES_PER_LEVEL = 5L;
    private static final int MAX_LEVEL = 10;
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ReferralRelationMapper relationMapper;
    private final ReferralRuleMapper ruleMapper;
    private final ReferralWithdrawalMapper withdrawalMapper;
    private final SysUserMapper sysUserMapper;
    private final WalletService walletService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindOnRegister(Long inviteeUserId, String inviteCode, String channel) {
        if (inviteeUserId == null || !StringUtils.hasText(inviteCode)) {
            return;
        }
        String code = inviteCode.trim();
        SysUser inviter = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, code)
                .eq(SysUser::getStatus, 1)
                .last("LIMIT 1"));
        if (inviter == null || Objects.equals(inviter.getId(), inviteeUserId)) {
            return;
        }
        Long existing = relationMapper.selectCount(new LambdaQueryWrapper<ReferralRelation>()
                .eq(ReferralRelation::getInviteeUserId, inviteeUserId));
        if (existing != null && existing > 0) {
            return;
        }
        ReferralRule rule = currentRule();
        if (rule == null || !isEnabled(rule)) {
            return;
        }
        if (rule.getMaxInvites() != null) {
            Long invited = relationMapper.selectCount(new LambdaQueryWrapper<ReferralRelation>()
                    .eq(ReferralRelation::getInviterUserId, inviter.getId()));
            if (invited != null && invited >= rule.getMaxInvites()) {
                return;
            }
        }
        ReferralRelation relation = new ReferralRelation();
        relation.setInviterUserId(inviter.getId());
        relation.setInviteeUserId(inviteeUserId);
        relation.setChannel(StringUtils.hasText(channel) ? channel.trim() : "邀请链接");
        relation.setStatus("PENDING");
        relation.setReward(nvl(rule.getInviterReward()));
        relation.setPaidAmount(BigDecimal.ZERO);
        relation.setPaidOut(0);
        relation.setRegisteredAt(LocalDateTime.now());
        relation.setNote("注册绑定 · " + code);
        relationMapper.insert(relation);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void grantOnFirstPay(Long userId, BigDecimal amount, String orderNo) {
        if (userId == null) {
            return;
        }
        ReferralRelation relation = relationMapper.selectOne(new LambdaQueryWrapper<ReferralRelation>()
                .eq(ReferralRelation::getInviteeUserId, userId)
                .eq(ReferralRelation::getStatus, "PENDING")
                .orderByAsc(ReferralRelation::getId)
                .last("LIMIT 1"));
        if (relation == null) {
            return;
        }
        ReferralRule rule = currentRule();
        if (rule == null || !isEnabled(rule) || !"FIRST_PAY".equals(rule.getRewardCondition())) {
            return;
        }
        relation.setStatus("GRANTED");
        relation.setGrantedAt(LocalDateTime.now());
        relation.setBizNo("REFERRAL-" + relation.getId());
        relation.setPaidAmount(nvl(amount));
        if (relation.getPaidOut() == null) {
            relation.setPaidOut(0);
        }
        relationMapper.updateById(relation);

        BigDecimal inviteeReward = nvl(rule.getInviteeReward());
        if (inviteeReward.compareTo(BigDecimal.ZERO) > 0) {
            walletService.ensureAccount(userId);
            walletService.credit(userId, inviteeReward, "REWARD",
                    "推荐首充奖励 · 邀请关系 #" + relation.getId(),
                    "REFERRAL-FIRSTPAY-" + relation.getId());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ReferralOverviewVO overview(Long userId, int page, int size) {
        ReferralOverviewVO vo = new ReferralOverviewVO();
        List<ReferralRelation> all = relationMapper.selectList(new LambdaQueryWrapper<ReferralRelation>()
                .eq(ReferralRelation::getInviterUserId, userId));
        BigDecimal totalAmount = BigDecimal.ZERO;
        BigDecimal pendingReward = BigDecimal.ZERO;
        BigDecimal paidReward = BigDecimal.ZERO;
        long active = 0;
        for (ReferralRelation relation : all) {
            totalAmount = totalAmount.add(nvl(relation.getPaidAmount()));
            if ("GRANTED".equals(relation.getStatus())) {
                active++;
                if (isPaidOut(relation)) {
                    paidReward = paidReward.add(nvl(relation.getReward()));
                } else {
                    pendingReward = pendingReward.add(nvl(relation.getReward()));
                }
            }
        }
        vo.setTotalAmount(totalAmount);
        vo.setPendingReward(pendingReward);
        vo.setPaidReward(paidReward);
        vo.setInvitees(all.size());
        vo.setActiveInvitees(active);
        applyLevel(vo, all.size());

        ReferralRule rule = currentRule();
        vo.setInviteReward(rule == null ? BigDecimal.ZERO : nvl(rule.getInviterReward()));
        vo.setReferralLink(buildLink(rule, userId));
        vo.setRecords(records(userId, page, size));
        return vo;
    }

    @Override
    @Transactional(readOnly = true)
    public ReferralOverviewVO.Paged<ReferralOverviewVO.Record> records(Long userId, int page, int size) {
        int current = Math.max(1, page);
        int pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        Page<ReferralRelation> result = relationMapper.selectPage(new Page<>(current, pageSize),
                new LambdaQueryWrapper<ReferralRelation>()
                        .eq(ReferralRelation::getInviterUserId, userId)
                        .orderByDesc(ReferralRelation::getId));
        Map<Long, SysUser> users = loadUsers(result.getRecords().stream()
                .map(ReferralRelation::getInviteeUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList()));
        ReferralOverviewVO.Paged<ReferralOverviewVO.Record> paged = new ReferralOverviewVO.Paged<>();
        paged.setList(result.getRecords().stream()
                .map(row -> toRecord(row, users))
                .collect(Collectors.toList()));
        paged.setTotal(result.getTotal());
        paged.setPage(current);
        paged.setSize(pageSize);
        return paged;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BigDecimal withdraw(Long userId, BigDecimal requestedAmount) {
        // 先开户并持有用户级行锁，避免并发提现重复入账
        walletService.ensureAccount(userId);
        walletService.lockAccount(userId);
        List<ReferralRelation> pending = relationMapper.selectList(new LambdaQueryWrapper<ReferralRelation>()
                .eq(ReferralRelation::getInviterUserId, userId)
                .eq(ReferralRelation::getStatus, "GRANTED")
                .eq(ReferralRelation::getPaidOut, 0));
        BigDecimal available = pending.stream()
                .map(row -> nvl(row.getReward()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (available.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "当前没有可提现的推荐奖励");
        }
        if (requestedAmount != null && requestedAmount.compareTo(BigDecimal.ZERO) > 0
                && requestedAmount.compareTo(available) != 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "提现金额需等于可提现奖励");
        }
        String bizNo = "REFERRAL-WITHDRAW-" + userId + "-" + System.currentTimeMillis();
        walletService.credit(userId, available, "REWARD", "推荐奖励提现", bizNo);

        ReferralWithdrawal withdrawal = new ReferralWithdrawal();
        withdrawal.setUserId(userId);
        withdrawal.setAmount(available);
        withdrawal.setBizNo(bizNo);
        withdrawal.setRelationIds(pending.stream()
                .map(row -> String.valueOf(row.getId()))
                .collect(Collectors.joining(",")));
        withdrawalMapper.insert(withdrawal);
        for (ReferralRelation relation : pending) {
            relation.setPaidOut(1);
            relationMapper.updateById(relation);
        }
        return available;
    }

    private ReferralRule currentRule() {
        return ruleMapper.selectOne(new LambdaQueryWrapper<ReferralRule>()
                .orderByAsc(ReferralRule::getId)
                .last("LIMIT 1"));
    }

    private boolean isEnabled(ReferralRule rule) {
        return rule.getEnabled() != null && rule.getEnabled() == 1;
    }

    private boolean isPaidOut(ReferralRelation relation) {
        return relation.getPaidOut() != null && relation.getPaidOut() == 1;
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private Map<Long, SysUser> loadUsers(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> distinct = ids.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (distinct.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, SysUser> result = new HashMap<>();
        for (SysUser user : sysUserMapper.selectBatchIds(distinct)) {
            result.put(user.getId(), user);
        }
        return result;
    }

    private ReferralOverviewVO.Record toRecord(ReferralRelation row, Map<Long, SysUser> users) {
        SysUser user = users.get(row.getInviteeUserId());
        ReferralOverviewVO.Record vo = new ReferralOverviewVO.Record();
        vo.setId(row.getId());
        vo.setName(user == null ? "用户 -" : (StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername()));
        vo.setUsername(user == null ? null : user.getUsername());
        vo.setRegisteredAt(format(row.getRegisteredAt()));
        vo.setStatus(mapStatus(row.getStatus()));
        vo.setSpent(nvl(row.getPaidAmount()));
        vo.setReward(nvl(row.getReward()));
        return vo;
    }

    private String mapStatus(String status) {
        if ("GRANTED".equals(status)) {
            return "有效";
        }
        if ("VOID".equals(status)) {
            return "已失效";
        }
        return "待激活";
    }

    private String format(LocalDateTime time) {
        return time == null ? "" : time.format(TIME_FORMATTER);
    }

    private void applyLevel(ReferralOverviewVO vo, long invitees) {
        int level = (int) Math.min(MAX_LEVEL, 1 + invitees / INVITEES_PER_LEVEL);
        vo.setLevel("L" + level);
        if (level >= MAX_LEVEL) {
            vo.setNextLevel("已达最高");
            vo.setProgress(100);
            vo.setNeedMore(0);
        } else {
            vo.setNextLevel("L" + (level + 1));
            vo.setProgress((int) ((invitees % INVITEES_PER_LEVEL) * 20));
            vo.setNeedMore((int) (INVITEES_PER_LEVEL - invitees % INVITEES_PER_LEVEL));
        }
    }

    private String buildLink(ReferralRule rule, Long userId) {
        String domain = rule == null || !StringUtils.hasText(rule.getLinkDomain())
                ? "https://lingxi.ai/invite" : rule.getLinkDomain().trim();
        SysUser user = sysUserMapper.selectById(userId);
        String ref = user == null ? "" : user.getUsername();
        return domain + (domain.contains("?") ? "&ref=" : "?ref=") + ref;
    }
}

package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.entity.BizOrder;
import com.lingxi.entity.SysUser;
import com.lingxi.mapper.BizOrderMapper;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.AdminOrderService;
import com.lingxi.vo.AdminOrderListVO;
import com.lingxi.vo.AdminOrderVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理端订单查询实现。
 *
 * <p>只读查询全平台订单，不改动订单状态；管理员权限在网关层与服务层双重校验。</p>
 */
@Service
@RequiredArgsConstructor
public class AdminOrderServiceImpl implements AdminOrderService {

    /** 单页最大条数，与全局分页上限保持一致 */
    private static final int MAX_PAGE_SIZE = 100;

    /** 关键字命中用户时最多取 200 个 ID，避免 IN 条件过长 */
    private static final int MAX_USER_FILTER = 200;

    private static final Set<String> STATUSES = new HashSet<>(Arrays.asList(
            "PENDING", "PAID", "CANCELLED", "REFUNDING", "REFUNDED"));

    private static final Set<String> TYPES = new HashSet<>(Arrays.asList(
            "RECHARGE", "SUBSCRIPTION", "CONSUME", "REDEEM"));

    private static final Set<String> PAY_METHODS = new HashSet<>(Arrays.asList(
            "ALIPAY", "WECHAT", "REDEEM", "CREDITS"));

    private final BizOrderMapper orderMapper;
    private final SysUserMapper sysUserMapper;

    @Override
    @Transactional(readOnly = true)
    public AdminOrderListVO list(int page, int size, String status, String type, String payMethod, String keyword) {
        requireAdmin();

        String statusFilter = normalizeFilter(status, STATUSES);
        String typeFilter = normalizeFilter(type, TYPES);
        String payMethodFilter = normalizeFilter(payMethod, PAY_METHODS);
        String keywordFilter = StringUtils.hasText(keyword) ? keyword.trim() : null;
        String likeKeyword = keywordFilter == null ? null : escapeLike(keywordFilter);
        List<Long> keywordUserIds = keywordFilter == null
                ? Collections.emptyList()
                : findUserIds(likeKeyword);

        // 分页与统计共用同一套筛选条件；统计不走分页插件、不带排序，由 SQL 直接聚合
        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        Page<BizOrder> result = orderMapper.selectPage(
                new Page<>(current, pageSize),
                buildWrapper(statusFilter, typeFilter, payMethodFilter, likeKeyword, keywordUserIds, true));

        Map<Long, SysUser> users = loadUsers(result.getRecords());
        List<AdminOrderVO> records = result.getRecords().stream()
                .map(order -> toVO(order, users.get(order.getUserId())))
                .collect(Collectors.toList());

        AdminOrderListVO vo = new AdminOrderListVO();
        vo.setList(records);
        vo.setTotal(result.getTotal());
        vo.setPage(current);
        vo.setSize(pageSize);
        LambdaQueryWrapper<BizOrder> statsWrapper = buildWrapper(
                statusFilter, typeFilter, payMethodFilter, likeKeyword, keywordUserIds, false);
        // 自定义聚合 SQL 不会自动附加逻辑删除条件，需显式带上
        statsWrapper.eq(BizOrder::getDeleted, 0);
        vo.setStats(buildStats(orderMapper.selectStats(statsWrapper)));
        return vo;
    }

    private LambdaQueryWrapper<BizOrder> buildWrapper(String status, String type, String payMethod,
                                                      String likeKeyword, List<Long> keywordUserIds,
                                                      boolean withOrder) {
        LambdaQueryWrapper<BizOrder> wrapper = new LambdaQueryWrapper<BizOrder>()
                .eq(status != null, BizOrder::getStatus, status)
                .eq(type != null, BizOrder::getType, type)
                .eq(payMethod != null, BizOrder::getPayMethod, payMethod);
        if (withOrder) {
            wrapper.orderByDesc(BizOrder::getId);
        }
        if (likeKeyword != null) {
            wrapper.and(inner -> {
                inner.like(BizOrder::getOrderNo, likeKeyword)
                        .or()
                        .like(BizOrder::getDescription, likeKeyword);
                if (!keywordUserIds.isEmpty()) {
                    inner.or().in(BizOrder::getUserId, keywordUserIds);
                }
            });
        }
        return wrapper;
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

    private Map<Long, SysUser> loadUsers(List<BizOrder> orders) {
        Set<Long> ids = orders.stream()
                .map(BizOrder::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return sysUserMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(SysUser::getId, user -> user, (left, right) -> left));
    }

    private AdminOrderListVO.Stats buildStats(Map<String, Object> row) {
        AdminOrderListVO.Stats stats = new AdminOrderListVO.Stats();
        if (row == null || row.isEmpty()) {
            return stats;
        }
        Object total = row.get("total");
        Object paidAmount = row.get("paidAmount");
        Object pending = row.get("pending");
        Object refunded = row.get("refunded");
        stats.setTotal(total instanceof Number ? ((Number) total).longValue() : 0L);
        stats.setPaidAmount(paidAmount == null ? BigDecimal.ZERO : new BigDecimal(paidAmount.toString()));
        stats.setPending(pending instanceof Number ? ((Number) pending).longValue() : 0L);
        stats.setRefunded(refunded instanceof Number ? ((Number) refunded).longValue() : 0L);
        return stats;
    }

    private AdminOrderVO toVO(BizOrder order, SysUser user) {
        AdminOrderVO vo = new AdminOrderVO();
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setDescription(order.getDescription());
        vo.setType(order.getType());
        vo.setAmount(order.getAmount());
        vo.setPayMethod(order.getPayMethod());
        vo.setStatus(order.getStatus());
        vo.setPaidAt(order.getPaidAt());
        vo.setCreatedAt(order.getCreatedAt());
        vo.setUpdatedAt(order.getUpdatedAt());
        if (user != null) {
            vo.setUser(StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername());
            vo.setUsername(user.getUsername());
        } else {
            vo.setUser("用户 -");
            vo.setUsername(null);
        }
        return vo;
    }

    /**
     * 转义 LIKE 通配符，避免 "%" 或 "_" 退化为全表匹配。
     */
    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private String normalizeFilter(String value, Set<String> allowed) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return normalized;
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }
}

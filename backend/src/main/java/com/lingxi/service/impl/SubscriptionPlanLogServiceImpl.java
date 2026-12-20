package com.lingxi.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.entity.SubscriptionPlan;
import com.lingxi.entity.SubscriptionPlanLog;
import com.lingxi.mapper.SubscriptionPlanLogMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.SubscriptionPlanLogService;
import com.lingxi.vo.PageResult;
import com.lingxi.vo.SubscriptionPlanLogVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 订阅套餐变更记录实现。写操作由套餐更新在同一事务内调用，读操作仅管理员可用。
 */
@Service
@RequiredArgsConstructor
public class SubscriptionPlanLogServiceImpl implements SubscriptionPlanLogService {

    private static final int MAX_PAGE_SIZE = 100;

    private final SubscriptionPlanLogMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public PageResult<SubscriptionPlanLogVO> list(int page, int size) {
        requireAdmin();
        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        Page<SubscriptionPlanLog> result = mapper.selectPage(new Page<>(current, pageSize),
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SubscriptionPlanLog>()
                        .orderByDesc(SubscriptionPlanLog::getId));
        List<SubscriptionPlanLogVO> records = result.getRecords().stream()
                .map(SubscriptionPlanLogVO::from).collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), current, pageSize);
    }

    @Override
    public void record(SubscriptionPlan before, SubscriptionPlan after, String operator) {
        SubscriptionPlanLog row = new SubscriptionPlanLog();
        row.setPlanId(after.getId());
        row.setPlanName(after.getName());
        row.setAction(snapshot(before) + " → " + snapshot(after));
        row.setOperator(operator == null || operator.isEmpty() ? "管理员" : operator);
        mapper.insert(row);
    }

    /** 关键字段摘要，与管理端变更记录的展示格式保持一致。 */
    private String snapshot(SubscriptionPlan plan) {
        if (plan == null) {
            return "—";
        }
        return "标识 " + nvl(plan.getPlanKey())
                + " / 排序 " + nvl(plan.getSortOrder())
                + " / 月付 ¥" + nvl(plan.getMonthlyPrice())
                + " / 积分 " + nvl(plan.getCreditsPerMonth());
    }

    private String nvl(Object value) {
        return value == null ? "—" : String.valueOf(value);
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }
}

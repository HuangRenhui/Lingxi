package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.entity.SysUser;
import com.lingxi.entity.UserSubscription;
import com.lingxi.mapper.ReportMapper;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.mapper.UserSubscriptionMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.ReportService;
import com.lingxi.vo.ReportOverviewVO;
import com.lingxi.vo.ReportShareVO;
import com.lingxi.vo.ReportTopModelVO;
import com.lingxi.vo.ReportTopUserVO;
import com.lingxi.vo.ReportTrendPointVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 数据报表服务实现。
 *
 * <p>报表直接基于订单、用户、订阅与用量记录实时聚合，不维护日报表；
 * 数据量增长后可在 B11 后续迭代引入离线汇总表。</p>
 */
@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 50;
    private static final int DEFAULT_DAYS = 29;

    private final ReportMapper reportMapper;
    private final SysUserMapper sysUserMapper;
    private final UserSubscriptionMapper userSubscriptionMapper;

    @Override
    public ReportOverviewVO overview(LocalDate startDate, LocalDate endDate) {
        requireAdmin();
        Range range = resolveRange(startDate, endDate);

        Map<String, Object> orderRow = reportMapper.selectOrderOverview(
                range.startTime, range.endExclusive);
        Map<String, Object> userRow = reportMapper.selectUserOverview(
                range.startTime, range.endExclusive);
        Map<String, Object> usageRow = reportMapper.selectUsageOverview(
                range.startTime, range.endExclusive);

        ReportOverviewVO vo = new ReportOverviewVO();
        BigDecimal revenue = money(orderRow, "revenue");
        long paidOrders = longValue(orderRow, "paid_orders");
        vo.setRevenue(revenue);
        vo.setOrderCount(longValue(orderRow, "order_count"));
        vo.setPaidOrderCount(paidOrders);
        vo.setAverageOrderAmount(paidOrders == 0
                ? BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP)
                : revenue.divide(BigDecimal.valueOf(paidOrders), 6, RoundingMode.HALF_UP));
        vo.setNewUsers(longValue(userRow, "new_users"));
        vo.setTotalUsers(longValue(userRow, "total_users"));
        vo.setActiveUsers(longValue(usageRow, "active_users"));
        vo.setUsageRequests(longValue(usageRow, "requests"));
        BigDecimal credits = money(usageRow, "credits");
        BigDecimal cost = money(usageRow, "cost");
        vo.setUsageCredits(credits);
        vo.setUsageCost(cost);
        vo.setGrossMargin(grossMargin(credits, cost));
        vo.setActiveSubscriptions(longValue(userRow, "active_subscriptions"));
        return vo;
    }

    @Override
    public List<ReportTrendPointVO> trend(LocalDate startDate, LocalDate endDate, String granularity) {
        requireAdmin();
        Range range = resolveRange(startDate, endDate);
        String format = periodFormat(granularity);
        Map<String, ReportTrendPointVO> points = new TreeMap<>();

        for (Map<String, Object> row : reportMapper.selectCreatedOrderTrend(
                range.startTime, range.endExclusive, format)) {
            point(points, text(row, "period")).setOrders(longValue(row, "orders"));
        }
        for (Map<String, Object> row : reportMapper.selectPaidOrderTrend(
                range.startTime, range.endExclusive, format)) {
            ReportTrendPointVO point = point(points, text(row, "period"));
            point.setRevenue(money(row, "revenue"));
            point.setPaidOrders(longValue(row, "paid_orders"));
        }
        for (Map<String, Object> row : reportMapper.selectUsageTrend(
                range.startTime, range.endExclusive, format)) {
            ReportTrendPointVO point = point(points, text(row, "period"));
            point.setRequests(longValue(row, "requests"));
            point.setCredits(money(row, "credits"));
        }
        for (Map<String, Object> row : reportMapper.selectNewUserTrend(
                range.startTime, range.endExclusive, format)) {
            point(points, text(row, "period")).setNewUsers(longValue(row, "new_users"));
        }
        return new ArrayList<>(points.values());
    }

    @Override
    public List<ReportTopModelVO> topModels(LocalDate startDate, LocalDate endDate, Integer limit) {
        requireAdmin();
        Range range = resolveRange(startDate, endDate);
        int top = resolveLimit(limit);
        long totalRequests = longValue(reportMapper.selectUsageCount(
                range.startTime, range.endExclusive), "total_requests");

        List<Map<String, Object>> rows = reportMapper.selectTopModels(
                range.startTime, range.endExclusive, top);
        List<ReportTopModelVO> result = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            ReportTopModelVO vo = new ReportTopModelVO();
            vo.setModel(text(row, "model"));
            vo.setRequests(longValue(row, "requests"));
            vo.setCredits(money(row, "credits"));
            vo.setCost(money(row, "cost"));
            vo.setShare(percent(vo.getRequests(), totalRequests));
            result.add(vo);
        }
        return result;
    }

    @Override
    public List<ReportTopUserVO> topUsers(LocalDate startDate, LocalDate endDate, Integer limit) {
        requireAdmin();
        Range range = resolveRange(startDate, endDate);
        int top = resolveLimit(limit);

        List<Map<String, Object>> rows = reportMapper.selectTopUsers(
                range.startTime, range.endExclusive, top);
        if (rows.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> userIds = rows.stream()
                .map(row -> longValue(row, "user_id"))
                .filter(id -> id > 0)
                .distinct()
                .collect(Collectors.toList());
        Map<Long, SysUser> users = userIds.isEmpty()
                ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, user -> user, (left, right) -> left));
        Map<Long, String> planNames = userIds.isEmpty()
                ? Collections.emptyMap()
                : userSubscriptionMapper.selectList(new LambdaQueryWrapper<UserSubscription>()
                        .in(UserSubscription::getUserId, userIds)
                        .eq(UserSubscription::getActiveFlag, 1))
                        .stream()
                        .collect(Collectors.toMap(UserSubscription::getUserId,
                                subscription -> StringUtils.hasText(subscription.getPlanName())
                                        ? subscription.getPlanName() : "—",
                                (left, right) -> left));

        List<ReportTopUserVO> result = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            long userId = longValue(row, "user_id");
            SysUser user = users.get(userId);
            ReportTopUserVO vo = new ReportTopUserVO();
            vo.setUserId(userId);
            vo.setUsername(user == null ? null : user.getUsername());
            vo.setNickname(user == null ? null : user.getNickname());
            String planName = planNames.get(userId);
            vo.setPlanName(StringUtils.hasText(planName) ? planName : "—");
            vo.setRequests(longValue(row, "requests"));
            vo.setCredits(money(row, "credits"));
            vo.setCost(money(row, "cost"));
            result.add(vo);
        }
        return result;
    }

    @Override
    public List<ReportShareVO> distribution(LocalDate startDate, LocalDate endDate, String dimension) {
        requireAdmin();
        Range range = resolveRange(startDate, endDate);
        String resolved = resolveDimension(dimension);
        if ("plan".equals(resolved)) {
            return planDistribution();
        }

        List<Map<String, Object>> rows = reportMapper.selectServiceDistribution(
                range.startTime, range.endExclusive);
        long total = rows.stream().mapToLong(row -> longValue(row, "record_count")).sum();
        List<ReportShareVO> result = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            ReportShareVO vo = new ReportShareVO();
            vo.setName(text(row, "name"));
            vo.setCount(longValue(row, "record_count"));
            vo.setCredits(money(row, "credits"));
            vo.setPercent(percent(vo.getCount(), total));
            result.add(vo);
        }
        return result;
    }

    private List<ReportShareVO> planDistribution() {
        List<Map<String, Object>> rows = reportMapper.selectPlanDistribution();
        long total = rows.stream().mapToLong(row -> longValue(row, "record_count")).sum();
        Map<String, ReportShareVO> merged = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String name = text(row, "name");
            String planName = StringUtils.hasText(name) ? name : "—";
            ReportShareVO vo = merged.computeIfAbsent(planName, key -> {
                ReportShareVO item = new ReportShareVO();
                item.setName(key);
                item.setCredits(BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP));
                return item;
            });
            vo.setCount(vo.getCount() + longValue(row, "record_count"));
        }
        for (ReportShareVO vo : merged.values()) {
            vo.setPercent(percent(vo.getCount(), total));
        }
        return new ArrayList<>(merged.values());
    }

    private ReportTrendPointVO point(Map<String, ReportTrendPointVO> points, String period) {
        return points.computeIfAbsent(period, key -> {
            ReportTrendPointVO vo = new ReportTrendPointVO();
            vo.setPeriod(key);
            vo.setRevenue(BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP));
            vo.setCredits(BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP));
            return vo;
        });
    }

    private Range resolveRange(LocalDate startDate, LocalDate endDate) {
        LocalDate end = endDate == null ? LocalDate.now() : endDate;
        LocalDate start = startDate == null ? end.minusDays(DEFAULT_DAYS) : startDate;
        if (start.isAfter(end)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return new Range(start.atStartOfDay(), end.plusDays(1).atStartOfDay());
    }

    private int resolveLimit(Integer limit) {
        int value = limit == null ? DEFAULT_LIMIT : limit;
        if (value < 1 || value > MAX_LIMIT) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return value;
    }

    private String periodFormat(String granularity) {
        String value = StringUtils.hasText(granularity)
                ? granularity.trim().toLowerCase(Locale.ROOT) : "day";
        switch (value) {
            case "day":
                return "%Y-%m-%d";
            case "week":
                return "%x-W%v";
            case "month":
                return "%Y-%m";
            default:
                throw new BusinessException(ResultCode.PARAM_ERROR);
        }
    }

    private String resolveDimension(String dimension) {
        String value = StringUtils.hasText(dimension)
                ? dimension.trim().toLowerCase(Locale.ROOT) : "service";
        if ("service".equals(value) || "plan".equals(value)) {
            return value;
        }
        throw new BusinessException(ResultCode.PARAM_ERROR);
    }

    private BigDecimal grossMargin(BigDecimal credits, BigDecimal cost) {
        if (credits == null || credits.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return credits.subtract(cost == null ? BigDecimal.ZERO : cost)
                .multiply(BigDecimal.valueOf(100))
                .divide(credits, 2, RoundingMode.HALF_UP);
    }

    private BigDecimal percent(long part, long total) {
        if (total <= 0) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(part).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }

    private String text(Map<String, Object> row, String key) {
        Object value = value(row, key);
        return value == null ? null : String.valueOf(value);
    }

    private Object value(Map<String, Object> row, String key) {
        if (row == null || row.isEmpty()) {
            return null;
        }
        Object direct = row.get(key);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private long longValue(Map<String, Object> row, String key) {
        Object value = value(row, key);
        if (value == null) {
            return 0L;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private BigDecimal decimalValue(Map<String, Object> row, String key) {
        Object value = value(row, key);
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        if (value instanceof Number) {
            return new BigDecimal(value.toString());
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    private BigDecimal money(Map<String, Object> row, String key) {
        return decimalValue(row, key).setScale(6, RoundingMode.HALF_UP);
    }

    /**
     * 解析后的日期区间：查询使用左闭右开区间。
     */
    private static final class Range {
        private final LocalDateTime startTime;
        private final LocalDateTime endExclusive;

        private Range(LocalDateTime startTime, LocalDateTime endExclusive) {
            this.startTime = startTime;
            this.endExclusive = endExclusive;
        }
    }
}

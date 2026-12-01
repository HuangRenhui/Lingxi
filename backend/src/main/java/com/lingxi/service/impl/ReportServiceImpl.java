package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.ReportQuery;
import com.lingxi.entity.BizOrder;
import com.lingxi.entity.SysUser;
import com.lingxi.entity.UsageRecord;
import com.lingxi.entity.UserSubscription;
import com.lingxi.mapper.BizOrderMapper;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.mapper.UsageRecordMapper;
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
import java.util.Comparator;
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

    private final BizOrderMapper orderMapper;
    private final UsageRecordMapper usageRecordMapper;
    private final SysUserMapper sysUserMapper;
    private final UserSubscriptionMapper userSubscriptionMapper;

    @Override
    public ReportOverviewVO overview(ReportQuery query) {
        requireAdmin();
        Range range = resolveRange(query);

        Map<String, Object> revenueRow = first(orderMapper.selectMaps(new QueryWrapper<BizOrder>()
                .select("COALESCE(SUM(amount), 0) AS revenue", "COUNT(*) AS paid_orders")
                .in("status", "PAID", "REFUNDING")
                .ge("paid_at", range.startTime)
                .lt("paid_at", range.endExclusive)));
        Long orderCount = orderMapper.selectCount(new LambdaQueryWrapper<BizOrder>()
                .ge(BizOrder::getCreatedAt, range.startTime)
                .lt(BizOrder::getCreatedAt, range.endExclusive));
        Long newUsers = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .ge(SysUser::getCreatedAt, range.startTime)
                .lt(SysUser::getCreatedAt, range.endExclusive));
        Long totalUsers = sysUserMapper.selectCount(new LambdaQueryWrapper<>());
        Long activeSubscriptions = userSubscriptionMapper.selectCount(
                new LambdaQueryWrapper<UserSubscription>()
                        .eq(UserSubscription::getActiveFlag, 1));

        Map<String, Object> usageRow = first(usageRecordMapper.selectMaps(new QueryWrapper<UsageRecord>()
                .select("COUNT(*) AS requests",
                        "COUNT(DISTINCT user_id) AS active_users",
                        "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits",
                        "COALESCE(SUM(cost_amount), 0) AS cost")
                .ge("created_at", range.startTime)
                .lt("created_at", range.endExclusive)));

        ReportOverviewVO vo = new ReportOverviewVO();
        BigDecimal revenue = money(revenueRow, "revenue");
        long paidOrders = longValue(revenueRow, "paid_orders");
        vo.setRevenue(revenue);
        vo.setOrderCount(orderCount == null ? 0 : orderCount);
        vo.setPaidOrderCount(paidOrders);
        vo.setAverageOrderAmount(paidOrders == 0
                ? BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP)
                : revenue.divide(BigDecimal.valueOf(paidOrders), 6, RoundingMode.HALF_UP));
        vo.setNewUsers(newUsers == null ? 0 : newUsers);
        vo.setTotalUsers(totalUsers == null ? 0 : totalUsers);
        vo.setActiveUsers(longValue(usageRow, "active_users"));
        vo.setUsageRequests(longValue(usageRow, "requests"));
        BigDecimal credits = money(usageRow, "credits");
        BigDecimal cost = money(usageRow, "cost");
        vo.setUsageCredits(credits);
        vo.setUsageCost(cost);
        vo.setGrossMargin(grossMargin(credits, cost));
        vo.setActiveSubscriptions(activeSubscriptions == null ? 0 : activeSubscriptions);
        return vo;
    }

    @Override
    public List<ReportTrendPointVO> trend(ReportQuery query) {
        requireAdmin();
        Range range = resolveRange(query);
        String format = periodFormat(query == null ? null : query.getGranularity());
        Map<String, ReportTrendPointVO> points = new TreeMap<>();

        List<Map<String, Object>> orderRows = orderMapper.selectMaps(new QueryWrapper<BizOrder>()
                .select("DATE_FORMAT(created_at, '" + format + "') AS period", "COUNT(*) AS orders")
                .ge("created_at", range.startTime)
                .lt("created_at", range.endExclusive)
                .groupBy("period"));
        for (Map<String, Object> row : orderRows) {
            point(points, text(row, "period")).setOrders(longValue(row, "orders"));
        }

        List<Map<String, Object>> paidRows = orderMapper.selectMaps(new QueryWrapper<BizOrder>()
                .select("DATE_FORMAT(paid_at, '" + format + "') AS period",
                        "COALESCE(SUM(amount), 0) AS revenue",
                        "COUNT(*) AS paid_orders")
                .in("status", "PAID", "REFUNDING")
                .ge("paid_at", range.startTime)
                .lt("paid_at", range.endExclusive)
                .groupBy("period"));
        for (Map<String, Object> row : paidRows) {
            ReportTrendPointVO point = point(points, text(row, "period"));
            point.setRevenue(money(row, "revenue"));
            point.setPaidOrders(longValue(row, "paid_orders"));
        }

        List<Map<String, Object>> usageRows = usageRecordMapper.selectMaps(new QueryWrapper<UsageRecord>()
                .select("DATE_FORMAT(created_at, '" + format + "') AS period",
                        "COUNT(*) AS requests",
                        "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits")
                .ge("created_at", range.startTime)
                .lt("created_at", range.endExclusive)
                .groupBy("period"));
        for (Map<String, Object> row : usageRows) {
            ReportTrendPointVO point = point(points, text(row, "period"));
            point.setRequests(longValue(row, "requests"));
            point.setCredits(money(row, "credits"));
        }

        List<Map<String, Object>> userRows = sysUserMapper.selectMaps(new QueryWrapper<SysUser>()
                .select("DATE_FORMAT(created_at, '" + format + "') AS period", "COUNT(*) AS new_users")
                .ge("created_at", range.startTime)
                .lt("created_at", range.endExclusive)
                .groupBy("period"));
        for (Map<String, Object> row : userRows) {
            point(points, text(row, "period")).setNewUsers(longValue(row, "new_users"));
        }
        return new ArrayList<>(points.values());
    }

    @Override
    public List<ReportTopModelVO> topModels(ReportQuery query) {
        requireAdmin();
        Range range = resolveRange(query);
        int limit = resolveLimit(query);
        long totalRequests = countUsage(range);

        List<Map<String, Object>> rows = usageRecordMapper.selectMaps(new QueryWrapper<UsageRecord>()
                .select("model AS model",
                        "COUNT(*) AS requests",
                        "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits",
                        "COALESCE(SUM(cost_amount), 0) AS cost")
                .ge("created_at", range.startTime)
                .lt("created_at", range.endExclusive)
                .groupBy("model")
                .orderByDesc("requests")
                .last("LIMIT " + limit));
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
    public List<ReportTopUserVO> topUsers(ReportQuery query) {
        requireAdmin();
        Range range = resolveRange(query);
        int limit = resolveLimit(query);

        List<Map<String, Object>> rows = usageRecordMapper.selectMaps(new QueryWrapper<UsageRecord>()
                .select("user_id",
                        "COUNT(*) AS requests",
                        "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits",
                        "COALESCE(SUM(cost_amount), 0) AS cost")
                .ge("created_at", range.startTime)
                .lt("created_at", range.endExclusive)
                .groupBy("user_id")
                .orderByDesc("credits")
                .last("LIMIT " + limit));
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
                                UserSubscription::getPlanName, (left, right) -> left));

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
    public List<ReportShareVO> distribution(ReportQuery query) {
        requireAdmin();
        Range range = resolveRange(query);
        String dimension = resolveDimension(query == null ? null : query.getDimension());
        if ("plan".equals(dimension)) {
            return planDistribution();
        }

        List<Map<String, Object>> rows = usageRecordMapper.selectMaps(new QueryWrapper<UsageRecord>()
                .select("service AS name",
                        "COUNT(*) AS record_count",
                        "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits")
                .ge("created_at", range.startTime)
                .lt("created_at", range.endExclusive)
                .groupBy("service")
                .orderByDesc("record_count"));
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
        List<UserSubscription> subscriptions = userSubscriptionMapper.selectList(
                new LambdaQueryWrapper<UserSubscription>()
                        .select(UserSubscription::getPlanName)
                        .eq(UserSubscription::getActiveFlag, 1));
        Map<String, Long> counts = new LinkedHashMap<>();
        for (UserSubscription subscription : subscriptions) {
            String name = StringUtils.hasText(subscription.getPlanName())
                    ? subscription.getPlanName() : "—";
            counts.merge(name, 1L, Long::sum);
        }
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder()))
                .map(entry -> {
                    ReportShareVO vo = new ReportShareVO();
                    vo.setName(entry.getKey());
                    vo.setCount(entry.getValue());
                    vo.setCredits(BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP));
                    vo.setPercent(percent(entry.getValue(), total));
                    return vo;
                })
                .collect(Collectors.toList());
    }

    private long countUsage(Range range) {
        Long count = usageRecordMapper.selectCount(new LambdaQueryWrapper<UsageRecord>()
                .ge(UsageRecord::getCreatedAt, range.startTime)
                .lt(UsageRecord::getCreatedAt, range.endExclusive));
        return count == null ? 0 : count;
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

    private Range resolveRange(ReportQuery query) {
        ReportQuery source = query == null ? new ReportQuery() : query;
        LocalDate end = source.getEndDate() == null ? LocalDate.now() : source.getEndDate();
        LocalDate start = source.getStartDate() == null ? end.minusDays(DEFAULT_DAYS) : source.getStartDate();
        if (start.isAfter(end)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return new Range(start.atStartOfDay(), end.plusDays(1).atStartOfDay());
    }

    private int resolveLimit(ReportQuery query) {
        int limit = query == null || query.getLimit() == null ? DEFAULT_LIMIT : query.getLimit();
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return limit;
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

    private Map<String, Object> first(List<Map<String, Object>> rows) {
        return rows == null || rows.isEmpty() ? Collections.emptyMap() : rows.get(0);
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

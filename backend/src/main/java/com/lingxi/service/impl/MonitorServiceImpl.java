package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingxi.entity.AiTaskRun;
import com.lingxi.entity.ModelChannel;
import com.lingxi.mapper.AiTaskRunMapper;
import com.lingxi.mapper.ModelChannelMapper;
import com.lingxi.mapper.UsageRecordMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.service.MonitorService;
import com.lingxi.vo.MonitorOverviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 实时监控聚合实现：全部来自已有用量与运行记录，不引入新表。
 */
@Service
@RequiredArgsConstructor
public class MonitorServiceImpl implements MonitorService {

    private static final DateTimeFormatter HOUR_FORMATTER = DateTimeFormatter.ofPattern("HH:00");

    private final UsageRecordMapper usageRecordMapper;
    private final AiTaskRunMapper aiTaskRunMapper;
    private final ModelChannelMapper modelChannelMapper;

    @Override
    @Transactional(readOnly = true)
    public MonitorOverviewVO overview() {
        requireAdmin();
        LocalDateTime now = LocalDateTime.now();
        MonitorOverviewVO vo = new MonitorOverviewVO();

        vo.setOnlineUsers(usageRecordMapper.countRecentUsers(now.minusMinutes(5)));

        List<AiTaskRun> active = aiTaskRunMapper.selectList(new LambdaQueryWrapper<AiTaskRun>()
                .in(AiTaskRun::getStatus, "PENDING", "RUNNING"));
        vo.setQueueBacklog(active.size());
        vo.setRunning(active.stream().filter(run -> "RUNNING".equals(run.getStatus())).count());

        Map<String, Object> summary = usageRecordMapper.selectRecentSummary(now.minusHours(1));
        long total = longValue(summary.get("total_requests"));
        long success = longValue(summary.get("success_requests"));
        vo.setAvgLatencyMs(longValue(summary.get("avg_duration_ms")));
        vo.setErrorRate(total == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(total - success).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP));

        LocalDateTime dayStart = now.minusHours(23).withMinute(0).withSecond(0).withNano(0);
        vo.setHourlyPoints(buildTrend(usageRecordMapper.selectHourlyTrend(dayStart, now.plusHours(1))));
        return vo;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MonitorOverviewVO.Channel> channels() {
        requireAdmin();
        LocalDateTime start = LocalDateTime.now().minusHours(24);
        List<Map<String, Object>> rows = usageRecordMapper.selectChannelStats(start);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, ModelChannel> channels = modelChannelMapper.selectAllActive().stream()
                .collect(Collectors.toMap(ModelChannel::getId, Function.identity(), (first, ignored) -> first));
        return rows.stream().map(row -> {
            long channelId = longValue(row.get("channelId"));
            long calls = longValue(row.get("todayCalls"));
            long success = longValue(row.get("successCalls"));
            long latency = longValue(row.get("avgLatencyMs"));
            BigDecimal successRate = calls == 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(success).multiply(BigDecimal.valueOf(100))
                            .divide(BigDecimal.valueOf(calls), 1, RoundingMode.HALF_UP);
            ModelChannel config = channels.get(channelId);

            MonitorOverviewVO.Channel vo = new MonitorOverviewVO.Channel();
            vo.setName(config == null ? "渠道 #" + channelId : config.getName());
            vo.setRequests(calls);
            vo.setSuccessRate(successRate);
            vo.setLatency(latency);
            String status = healthOf(successRate, latency);
            vo.setStatus(status);
            vo.setNote(noteOf(status));
            return vo;
        }).collect(Collectors.toList());
    }

    private List<MonitorOverviewVO.TrendPoint> buildTrend(List<Map<String, Object>> rows) {
        Map<String, long[]> byHour = new LinkedHashMap<>();
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                String period = String.valueOf(row.get("period"));
                long[] value = byHour.computeIfAbsent(period, key -> new long[2]);
                value[0] += longValue(row.get("requests"));
                value[1] += decimalValue(row.get("credits")).longValue();
            }
        }
        // 从起点按小时补齐 24 个点，保证图表横轴稳定
        LocalDateTime cursor = LocalDateTime.now().minusHours(23).withMinute(0).withSecond(0).withNano(0);
        List<MonitorOverviewVO.TrendPoint> points = new ArrayList<>(24);
        for (int i = 0; i < 24; i++) {
            String period = cursor.format(HOUR_FORMATTER);
            long[] value = byHour.get(period);
            MonitorOverviewVO.TrendPoint point = new MonitorOverviewVO.TrendPoint();
            point.setDate(period);
            point.setRequests(value == null ? 0 : value[0]);
            point.setCredits(value == null ? BigDecimal.ZERO : BigDecimal.valueOf(value[1]));
            points.add(point);
            cursor = cursor.plusHours(1);
        }
        return points;
    }

    private String healthOf(BigDecimal successRate, long latency) {
        if (successRate.compareTo(BigDecimal.valueOf(95)) < 0 || latency > 2500) {
            return "DEGRADED";
        }
        if (successRate.compareTo(BigDecimal.valueOf(98)) < 0 || latency > 1500) {
            return "SLOW";
        }
        return "HEALTHY";
    }

    private String noteOf(String status) {
        if ("DEGRADED".equals(status)) {
            return "成功率或延迟异常";
        }
        if ("SLOW".equals(status)) {
            return "响应偏慢";
        }
        return "运行正常";
    }

    private long longValue(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    private BigDecimal decimalValue(Object value) {
        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        return value instanceof Number ? BigDecimal.valueOf(((Number) value).doubleValue()) : BigDecimal.ZERO;
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }
}

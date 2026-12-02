package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.UsageRecordCreateRequest;
import com.lingxi.entity.SysUser;
import com.lingxi.entity.UsageRecord;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.mapper.UsageRecordMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.UsageService;
import com.lingxi.vo.PageResult;
import com.lingxi.vo.UsageRecordVO;
import com.lingxi.vo.UsageStatsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 用量统计服务实现。
 *
 * <p>用量是审计数据，查询与统计只读；管理端补录与逻辑删除用于修正历史数据，
 * 不对已落库的 tokens、成本与扣费字段提供修改入口。</p>
 */
@Service
@RequiredArgsConstructor
public class UsageServiceImpl implements UsageService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_USER_FILTER = 200;
    private static final Set<String> SERVICES = new HashSet<>(Arrays.asList(
            "CHAT", "IMAGE", "VIDEO", "MUSIC"));

    private final UsageRecordMapper usageRecordMapper;
    private final SysUserMapper sysUserMapper;

    @Override
    public PageResult<UsageRecordVO> listMine(int page, int size, String service, String operation,
                                              String model, Integer statusCode, LocalDate startDate,
                                              LocalDate endDate, String keyword) {
        ResolvedQuery resolved = resolve(service, operation, model, statusCode,
                startDate, endDate, keyword, false);
        Page<UsageRecord> result = usageRecordMapper.selectPage(
                newPage(page, size), listWrapper(resolved, SecurityUtils.getUserId()));
        List<UsageRecordVO> records = result.getRecords().stream()
                .map(record -> toVO(record, null, false))
                .collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), result.getCurrent(), result.getSize());
    }

    @Override
    public UsageRecordVO getMine(Long id) {
        UsageRecord record = requireRecord(id);
        if (!SecurityUtils.getUserId().equals(record.getUserId())) {
            throw new BusinessException(ResultCode.USAGE_RECORD_NOT_OWNED);
        }
        return toVO(record, null, false);
    }

    @Override
    public UsageStatsVO statsMine(String service, String operation, String model, Integer statusCode,
                                  LocalDate startDate, LocalDate endDate, String keyword) {
        return buildStats(resolve(service, operation, model, statusCode,
                startDate, endDate, keyword, false), SecurityUtils.getUserId());
    }

    @Override
    public PageResult<UsageRecordVO> listAll(int page, int size, String service, String operation,
                                             String model, Integer statusCode, LocalDate startDate,
                                             LocalDate endDate, String keyword) {
        requireAdmin();
        ResolvedQuery resolved = resolve(service, operation, model, statusCode,
                startDate, endDate, keyword, true);
        Page<UsageRecord> result = usageRecordMapper.selectPage(
                newPage(page, size), listWrapper(resolved, null));
        Map<Long, SysUser> users = loadUsers(result.getRecords());
        List<UsageRecordVO> records = result.getRecords().stream()
                .map(record -> toVO(record, users.get(record.getUserId()), true))
                .collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), result.getCurrent(), result.getSize());
    }

    @Override
    public UsageRecordVO get(Long id) {
        requireAdmin();
        UsageRecord record = requireRecord(id);
        return toVO(record, sysUserMapper.selectById(record.getUserId()), true);
    }

    @Override
    public UsageStatsVO statsAll(String service, String operation, String model, Integer statusCode,
                                 LocalDate startDate, LocalDate endDate, String keyword) {
        requireAdmin();
        return buildStats(resolve(service, operation, model, statusCode,
                startDate, endDate, keyword, true), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UsageRecordVO create(UsageRecordCreateRequest request) {
        requireAdmin();
        SysUser user = sysUserMapper.selectById(request.getUserId());
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        String service = normalizeService(request.getService());
        if (service == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        String operation = requireText(request.getOperation());
        String model = requireText(request.getModel());
        int statusCode = request.getStatusCode() == null ? 200 : request.getStatusCode();
        if (statusCode < 100 || statusCode > 599) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }

        UsageRecord record = new UsageRecord();
        record.setUserId(user.getId());
        record.setRequestId(StringUtils.hasText(request.getRequestId())
                ? request.getRequestId().trim()
                : "MANUAL-" + UUID.randomUUID().toString().replace("-", ""));
        record.setService(service);
        record.setOperation(operation);
        record.setModel(model);
        record.setStatusCode(statusCode);
        record.setDurationMs(nonNegative(request.getDurationMs(), 0));
        record.setInputTokens(nonNegative(request.getInputTokens(), 0));
        record.setOutputTokens(nonNegative(request.getOutputTokens(), 0));
        record.setCachedTokens(nonNegative(request.getCachedTokens(), 0));
        record.setUnitCount(moneyOrZero(request.getUnitCount()));
        record.setCostAmount(moneyOrZero(request.getCostAmount()));
        record.setChargeCredits(moneyOrZero(request.getChargeCredits()));
        record.setBalanceAfter(moneyOrZero(request.getBalanceAfter()));
        record.setChannelId(request.getChannelId());
        record.setErrorMessage(trimToNull(request.getErrorMessage()));
        record.setCreatedAt(request.getCreatedAt() == null ? LocalDateTime.now() : request.getCreatedAt());

        try {
            usageRecordMapper.insert(record);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(ResultCode.DATA_CONFLICT);
        }
        return toVO(usageRecordMapper.selectById(record.getId()), user, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        requireAdmin();
        requireRecord(id);
        usageRecordMapper.deleteById(id);
    }

    /**
     * 查询记录；逻辑删除的记录视为不存在。
     */
    private UsageRecord requireRecord(Long id) {
        UsageRecord record = usageRecordMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(ResultCode.USAGE_RECORD_NOT_FOUND);
        }
        return record;
    }

    /**
     * 归一化筛选条件，非法输入统一按参数错误返回。
     */
    private ResolvedQuery resolve(String service, String operation, String model, Integer statusCode,
                                  LocalDate startDate, LocalDate endDate, String keyword,
                                  boolean admin) {
        ResolvedQuery resolved = new ResolvedQuery();
        resolved.service = normalizeService(service);
        resolved.operation = trimToNull(operation);
        resolved.model = trimToNull(model);
        resolved.statusCode = statusCode;
        if (resolved.statusCode != null
                && (resolved.statusCode < 100 || resolved.statusCode > 599)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        resolved.start = startDate == null ? null : startDate.atStartOfDay();
        resolved.endExclusive = endDate == null ? null : endDate.plusDays(1).atStartOfDay();
        String keywordFilter = trimToNull(keyword);
        if (keywordFilter != null) {
            resolved.keywordLike = escapeLike(keywordFilter);
            if (admin) {
                resolved.userIds = findUserIds(keywordFilter);
            }
        }
        return resolved;
    }

    private LambdaQueryWrapper<UsageRecord> listWrapper(ResolvedQuery resolved, Long userId) {
        LambdaQueryWrapper<UsageRecord> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(userId != null, UsageRecord::getUserId, userId)
                .eq(resolved.service != null, UsageRecord::getService, resolved.service)
                .eq(resolved.operation != null, UsageRecord::getOperation, resolved.operation)
                .eq(resolved.model != null, UsageRecord::getModel, resolved.model)
                .eq(resolved.statusCode != null, UsageRecord::getStatusCode, resolved.statusCode)
                .ge(resolved.start != null, UsageRecord::getCreatedAt, resolved.start)
                .lt(resolved.endExclusive != null, UsageRecord::getCreatedAt, resolved.endExclusive);
        if (resolved.keywordLike != null) {
            wrapper.and(inner -> {
                if (resolved.userIds != null && !resolved.userIds.isEmpty()) {
                    inner.in(UsageRecord::getUserId, resolved.userIds).or();
                }
                inner.like(UsageRecord::getOperation, resolved.keywordLike)
                        .or()
                        .like(UsageRecord::getModel, resolved.keywordLike);
            });
        }
        wrapper.orderByDesc(UsageRecord::getCreatedAt).orderByDesc(UsageRecord::getId);
        return wrapper;
    }

    private UsageStatsVO buildStats(ResolvedQuery resolved, Long userId) {
        UsageStatsVO stats = new UsageStatsVO();
        Map<String, Object> row = usageRecordMapper.selectSummary(userId, resolved.service,
                resolved.operation, resolved.model, resolved.statusCode, resolved.start,
                resolved.endExclusive, resolved.keywordLike, resolved.userIds);

        long total = longValue(row, "total_requests");
        long success = longValue(row, "success_requests");
        stats.setTotalRequests(total);
        stats.setSuccessRequests(success);
        stats.setSuccessRate(total == 0
                ? BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)
                : BigDecimal.valueOf(success).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP));
        stats.setTotalCredits(decimalValue(row, "total_credits").setScale(6, RoundingMode.HALF_UP));
        stats.setTotalCost(decimalValue(row, "total_cost").setScale(6, RoundingMode.HALF_UP));
        stats.setAvgDurationMs(decimalValue(row, "avg_duration_ms")
                .setScale(0, RoundingMode.HALF_UP).longValue());
        stats.setInputTokens(longValue(row, "input_tokens"));
        stats.setOutputTokens(longValue(row, "output_tokens"));
        stats.setCachedTokens(longValue(row, "cached_tokens"));
        stats.setTrend(buildTrend(resolved, userId));
        stats.setShare(buildShare(resolved, userId, total));
        return stats;
    }

    private List<UsageStatsVO.TrendPoint> buildTrend(ResolvedQuery resolved, Long userId) {
        List<Map<String, Object>> rows = usageRecordMapper.selectTrend(userId, resolved.service,
                resolved.operation, resolved.model, resolved.statusCode, resolved.start,
                resolved.endExclusive, resolved.keywordLike, resolved.userIds);
        List<UsageStatsVO.TrendPoint> points = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            UsageStatsVO.TrendPoint point = new UsageStatsVO.TrendPoint();
            point.setDate(text(row, "period"));
            point.setRequests(longValue(row, "requests"));
            point.setCredits(decimalValue(row, "credits").setScale(6, RoundingMode.HALF_UP));
            points.add(point);
        }
        return points;
    }

    private List<UsageStatsVO.ShareItem> buildShare(ResolvedQuery resolved, Long userId, long total) {
        List<Map<String, Object>> rows = usageRecordMapper.selectServiceShare(userId, resolved.service,
                resolved.operation, resolved.model, resolved.statusCode, resolved.start,
                resolved.endExclusive, resolved.keywordLike, resolved.userIds);
        List<UsageStatsVO.ShareItem> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            UsageStatsVO.ShareItem item = new UsageStatsVO.ShareItem();
            item.setService(text(row, "service"));
            item.setCount(longValue(row, "record_count"));
            item.setPercent(total == 0
                    ? BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)
                    : BigDecimal.valueOf(item.getCount()).multiply(BigDecimal.valueOf(100))
                            .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP));
            items.add(item);
        }
        return items;
    }

    /**
     * 管理端关键字命中用户 ID；最多取 200 个，避免 IN 条件过长。
     */
    private List<Long> findUserIds(String keyword) {
        String like = escapeLike(keyword);
        List<SysUser> users = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getId)
                .and(wrapper -> wrapper
                        .like(SysUser::getUsername, like)
                        .or()
                        .like(SysUser::getNickname, like))
                .last("LIMIT " + MAX_USER_FILTER));
        return users.stream().map(SysUser::getId).collect(Collectors.toList());
    }

    private Map<Long, SysUser> loadUsers(List<UsageRecord> records) {
        Set<Long> ids = records.stream()
                .map(UsageRecord::getUserId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return sysUserMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(SysUser::getId, user -> user, (left, right) -> left));
    }

    private Page<UsageRecord> newPage(int page, int size) {
        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        return new Page<>(current, pageSize);
    }

    private UsageRecordVO toVO(UsageRecord record, SysUser user, boolean withUser) {
        UsageRecordVO vo = new UsageRecordVO();
        vo.setId(record.getId());
        vo.setRequestId(record.getRequestId());
        vo.setService(record.getService());
        vo.setOperation(record.getOperation());
        vo.setModel(record.getModel());
        vo.setStatusCode(record.getStatusCode());
        vo.setDurationMs(record.getDurationMs());
        vo.setInputTokens(record.getInputTokens());
        vo.setOutputTokens(record.getOutputTokens());
        vo.setCachedTokens(record.getCachedTokens());
        vo.setUnitCount(record.getUnitCount());
        vo.setCostAmount(record.getCostAmount());
        vo.setChargeCredits(record.getChargeCredits());
        vo.setBalanceAfter(record.getBalanceAfter());
        vo.setChannelId(record.getChannelId());
        vo.setErrorMessage(record.getErrorMessage());
        vo.setCreatedAt(record.getCreatedAt());
        if (withUser) {
            vo.setUserId(record.getUserId());
            if (user != null) {
                vo.setUsername(user.getUsername());
                vo.setNickname(user.getNickname());
            }
        }
        return vo;
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }

    private String normalizeService(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!SERVICES.contains(normalized)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return normalized;
    }

    private String requireText(String value) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return trimmed;
    }

    private int nonNegative(Integer value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value < 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return value;
    }

    private BigDecimal moneyOrZero(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(6, RoundingMode.HALF_UP);
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return value.setScale(6, RoundingMode.HALF_UP);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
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

    /**
     * 解析后的筛选条件，避免每次查询重复做字符串归一与格式化。
     */
    private static final class ResolvedQuery {
        private String service;
        private String operation;
        private String model;
        private Integer statusCode;
        private LocalDateTime start;
        private LocalDateTime endExclusive;
        private String keywordLike;
        private List<Long> userIds;
    }
}

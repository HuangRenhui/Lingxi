package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.AdminPaymentChannelRequest;
import com.lingxi.entity.ProviderChannel;
import com.lingxi.mapper.ProviderChannelMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.AdminPaymentService;
import com.lingxi.vo.AdminPaymentVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理端支付渠道实现。
 *
 * <p>渠道配置落 provider_channel，交易统计从 biz_order 只读聚合；
 * 配置校验只检查本地完整性，不发起外部支付请求。</p>
 */
@Service
@RequiredArgsConstructor
public class AdminPaymentServiceImpl implements AdminPaymentService {

    /** 单页最大条数，与全局分页上限保持一致 */
    private static final int MAX_PAGE_SIZE = 100;

    private static final Set<String> MODES = new HashSet<>(Arrays.asList("PROD", "SANDBOX"));

    private static final Set<String> SETTLE_CYCLES =
            new HashSet<>(Arrays.asList("即时到账", "T+1", "T+3", "T+7"));

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ProviderChannelMapper channelMapper;

    @Override
    @Transactional(readOnly = true)
    public AdminPaymentVO summary(int page, int size, String keyword, String status, String mode) {
        requireAdmin();

        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        LambdaQueryWrapper<ProviderChannel> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String like = escapeLike(keyword.trim());
            wrapper.and(inner -> inner.like(ProviderChannel::getName, like)
                    .or().like(ProviderChannel::getCode, like)
                    .or().like(ProviderChannel::getMerchantId, like));
        }
        Integer enabled = parseStatus(status);
        if (enabled != null) {
            wrapper.eq(ProviderChannel::getEnabled, enabled);
        }
        if (StringUtils.hasText(mode)) {
            String normalized = mode.trim().toUpperCase(Locale.ROOT);
            if (!MODES.contains(normalized)) {
                throw new BusinessException(ResultCode.PARAM_ERROR);
            }
            wrapper.eq(ProviderChannel::getMode, normalized);
        }
        wrapper.orderByDesc(ProviderChannel::getId);

        Page<ProviderChannel> result = channelMapper.selectPage(new Page<>(current, pageSize), wrapper);
        Map<String, ChannelStats> statsByCode = loadStats();
        List<AdminPaymentVO.Channel> channels = result.getRecords().stream()
                .map(row -> toChannel(row, statsByCode.get(row.getCode())))
                .collect(Collectors.toList());

        AdminPaymentVO.Paged<AdminPaymentVO.Channel> paged = new AdminPaymentVO.Paged<>();
        paged.setList(channels);
        paged.setTotal(result.getTotal());
        paged.setPage(current);
        paged.setSize(pageSize);

        AdminPaymentVO vo = new AdminPaymentVO();
        vo.setChannels(paged);
        vo.setStats(buildStats(statsByCode.values(), result.getTotal()));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminPaymentVO.Channel create(AdminPaymentChannelRequest request) {
        requireAdmin();
        String code = validateAndNormalize(request);
        if (channelMapper.selectCount(new LambdaQueryWrapper<ProviderChannel>()
                .eq(ProviderChannel::getCode, code)) > 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        ProviderChannel entity = new ProviderChannel();
        applyRequest(entity, request, code, true);
        entity.setEnabled(request.getEnabled() != null && request.getEnabled() ? 1 : 0);
        channelMapper.insert(entity);
        return toChannel(entity, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminPaymentVO.Channel update(Long id, AdminPaymentChannelRequest request) {
        requireAdmin();
        ProviderChannel entity = id == null ? null : channelMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.PAYMENT_CHANNEL_NOT_FOUND);
        }
        String code = validateAndNormalize(request);
        if (channelMapper.selectCount(new LambdaQueryWrapper<ProviderChannel>()
                .eq(ProviderChannel::getCode, code)
                .ne(ProviderChannel::getId, id)) > 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        applyRequest(entity, request, code, false);
        entity.setEnabled(request.getEnabled() != null && request.getEnabled() ? 1 : 0);
        channelMapper.updateById(entity);
        return toChannel(entity, null);
    }

    @Override
    @Transactional(readOnly = true)
    public AdminPaymentVO.TestResult test(Long id) {
        requireAdmin();
        ProviderChannel entity = id == null ? null : channelMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.PAYMENT_CHANNEL_NOT_FOUND);
        }
        AdminPaymentVO.TestResult result = new AdminPaymentVO.TestResult();
        result.setCheckedAt(LocalDateTime.now().format(TIME_FORMATTER));
        if (entity.getEnabled() == null || entity.getEnabled() != 1) {
            result.setMessage("渠道已停用，请先启用后再校验");
            return result;
        }
        if (!StringUtils.hasText(entity.getMerchantId()) || "—".equals(entity.getMerchantId().trim())) {
            result.setMessage("商户号未配置，请先补充配置");
            return result;
        }
        String callback = entity.getCallbackUrl();
        if (!StringUtils.hasText(callback)
                || (!callback.startsWith("http://") && !callback.startsWith("https://"))) {
            result.setMessage("回调地址无效，请填写 http(s) 地址");
            return result;
        }
        result.setOk(true);
        result.setMessage("配置校验通过，支付渠道联调待接入");
        return result;
    }

    /**
     * 前端状态枚举转数据库标记；未知值按不过滤处理。
     */
    private Integer parseStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String normalized = status.trim().toLowerCase(Locale.ROOT);
        if ("enabled".equals(normalized)) {
            return 1;
        }
        if ("disabled".equals(normalized)) {
            return 0;
        }
        return null;
    }

    private String validateAndNormalize(AdminPaymentChannelRequest request) {
        if (request == null || !StringUtils.hasText(request.getName()) || !StringUtils.hasText(request.getCode())) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        String code = request.getCode().trim().toUpperCase(Locale.ROOT);
        if (!code.matches("^[A-Z0-9_]{2,32}$")) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        if (request.getFeeRate() == null
                || request.getFeeRate().compareTo(BigDecimal.ZERO) < 0
                || request.getFeeRate().compareTo(new BigDecimal("100")) > 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        String mode = request.getMode() == null ? "" : request.getMode().trim().toUpperCase(Locale.ROOT);
        if (!MODES.contains(mode)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        if (StringUtils.hasText(request.getSettleCycle())
                && !SETTLE_CYCLES.contains(request.getSettleCycle().trim())) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return code;
    }

    private void applyRequest(ProviderChannel entity, AdminPaymentChannelRequest request,
                              String code, boolean create) {
        String name = request.getName().trim();
        entity.setName(name);
        entity.setCode(code);
        entity.setMerchantId(StringUtils.hasText(request.getMerchantId())
                ? request.getMerchantId().trim() : "—");
        entity.setFeeRate(request.getFeeRate().setScale(2, RoundingMode.HALF_UP));
        entity.setSettleCycle(StringUtils.hasText(request.getSettleCycle())
                ? request.getSettleCycle().trim() : "T+1");
        entity.setCallbackUrl(StringUtils.hasText(request.getCallbackUrl())
                ? request.getCallbackUrl().trim() : "—");
        entity.setMode(request.getMode().trim().toUpperCase(Locale.ROOT));
        if (create || !StringUtils.hasText(entity.getLetter())) {
            entity.setLetter(name.substring(0, 1));
        }
        if (!StringUtils.hasText(entity.getColor())) {
            entity.setColor("#3b82f6");
        }
    }

    private Map<String, ChannelStats> loadStats() {
        Map<String, ChannelStats> result = new HashMap<>();
        LocalDateTime dayStart = LocalDate.now().atStartOfDay();
        for (Map<String, Object> row : channelMapper.selectPaymentStats(dayStart)) {
            String code = Objects.toString(row.get("payMethod"), "").trim().toUpperCase(Locale.ROOT);
            if (code.isEmpty()) {
                continue;
            }
            ChannelStats stats = result.computeIfAbsent(code, key -> new ChannelStats());
            stats.todayAmount = stats.todayAmount.add(decimal(row, "todayAmount"));
            stats.totalAmount = stats.totalAmount.add(decimal(row, "totalAmount"));
            stats.todayOrders += number(row, "todayOrders");
            stats.paidOrders += number(row, "paidOrders");
            stats.finishedOrders += number(row, "finishedOrders");
        }
        return result;
    }

    private AdminPaymentVO.Stats buildStats(java.util.Collection<ChannelStats> rows, long total) {
        BigDecimal todayAmount = BigDecimal.ZERO;
        BigDecimal totalAmount = BigDecimal.ZERO;
        long todayOrders = 0;
        long paidOrders = 0;
        long finishedOrders = 0;
        for (ChannelStats row : rows) {
            todayAmount = todayAmount.add(row.todayAmount);
            totalAmount = totalAmount.add(row.totalAmount);
            todayOrders += row.todayOrders;
            paidOrders += row.paidOrders;
            finishedOrders += row.finishedOrders;
        }
        AdminPaymentVO.Stats stats = new AdminPaymentVO.Stats();
        stats.setTodayAmount(todayAmount);
        stats.setTotalAmount(totalAmount);
        stats.setTodayOrders(todayOrders);
        stats.setSuccessRate(rate(paidOrders, finishedOrders));
        stats.setTotal(total);
        stats.setEnabled(channelMapper.selectCount(new LambdaQueryWrapper<ProviderChannel>()
                .eq(ProviderChannel::getEnabled, 1)));
        return stats;
    }

    private AdminPaymentVO.Channel toChannel(ProviderChannel entity, ChannelStats stats) {
        AdminPaymentVO.Channel vo = new AdminPaymentVO.Channel();
        vo.setId(String.valueOf(entity.getId()));
        vo.setName(entity.getName());
        vo.setCode(entity.getCode());
        vo.setLetter(StringUtils.hasText(entity.getLetter())
                ? entity.getLetter() : entity.getName().substring(0, 1));
        vo.setColor(StringUtils.hasText(entity.getColor()) ? entity.getColor() : "#3b82f6");
        vo.setEnabled(entity.getEnabled() != null && entity.getEnabled() == 1);
        vo.setMode(entity.getMode());
        vo.setMerchantId(entity.getMerchantId());
        vo.setFeeRate(entity.getFeeRate() == null ? BigDecimal.ZERO : entity.getFeeRate());
        vo.setSettleCycle(entity.getSettleCycle());
        vo.setCallbackUrl(entity.getCallbackUrl());
        vo.setUpdatedAt(entity.getUpdatedAt() == null
                ? "—" : entity.getUpdatedAt().format(TIME_FORMATTER));
        if (stats != null) {
            vo.setTodayAmount(stats.todayAmount);
            vo.setTodayOrders(stats.todayOrders);
            vo.setTotalAmount(stats.totalAmount);
            vo.setSuccessRate(rate(stats.paidOrders, stats.finishedOrders));
        }
        return vo;
    }

    private BigDecimal rate(long paidOrders, long finishedOrders) {
        if (finishedOrders <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(paidOrders)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(finishedOrders), 1, RoundingMode.HALF_UP);
    }

    private BigDecimal decimal(Map<String, Object> row, String key) {
        Object value = row == null ? null : row.get(key);
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal
                ? (BigDecimal) value : new BigDecimal(value.toString());
    }

    private long number(Map<String, Object> row, String key) {
        Object value = row == null ? null : row.get(key);
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    /**
     * 转义 LIKE 通配符，避免 "%" 或 "_" 退化为全表匹配。
     */
    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }

    /**
     * 单个渠道按 pay_method 聚合出的交易统计。
     */
    private static class ChannelStats {
        private BigDecimal todayAmount = BigDecimal.ZERO;
        private BigDecimal totalAmount = BigDecimal.ZERO;
        private long todayOrders;
        private long paidOrders;
        private long finishedOrders;
    }
}

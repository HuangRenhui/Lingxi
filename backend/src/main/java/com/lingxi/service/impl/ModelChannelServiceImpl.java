package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.ModelChannelCreateRequest;
import com.lingxi.dto.ModelChannelUpdateRequest;
import com.lingxi.entity.ModelChannel;
import com.lingxi.mapper.ModelChannelMapper;
import com.lingxi.mapper.UsageRecordMapper;
import com.lingxi.security.ChannelKeyCipher;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.ModelChannelService;
import com.lingxi.vo.ModelChannelVO;
import com.lingxi.vo.ModelOptionVO;
import com.lingxi.vo.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 模型渠道配置服务实现。
 */
@Service
@RequiredArgsConstructor
public class ModelChannelServiceImpl implements ModelChannelService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ModelChannelMapper modelChannelMapper;
    private final UsageRecordMapper usageRecordMapper;
    private final ChannelKeyCipher channelKeyCipher;

    @Override
    public PageResult<ModelChannelVO> list(int page, int size, String keyword, Integer enabled) {
        requireAdmin();
        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        String likeKeyword = StringUtils.hasText(keyword)
                ? keyword.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
                : null;
        LambdaQueryWrapper<ModelChannel> wrapper = new LambdaQueryWrapper<ModelChannel>()
                .and(likeKeyword != null, item -> item
                        .like(ModelChannel::getName, likeKeyword)
                        .or()
                        .like(ModelChannel::getProvider, likeKeyword)
                        .or()
                        .like(ModelChannel::getModel, likeKeyword))
                .eq(enabled != null, ModelChannel::getEnabled, enabled)
                .orderByDesc(ModelChannel::getId);
        Page<ModelChannel> result = modelChannelMapper.selectPage(new Page<>(current, pageSize), wrapper);
        List<ModelChannelVO> records = result.getRecords().stream()
                .map(this::toVO)
                .collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), current, pageSize);
    }

    @Override
    public ModelChannelVO get(Long id) {
        requireAdmin();
        return toVO(getChannel(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ModelChannelVO create(ModelChannelCreateRequest request) {
        requireAdmin();
        ModelChannel channel = new ModelChannel();
        channel.setName(trimRequired(request.getName()));
        channel.setProvider(trimRequired(request.getProvider()));
        channel.setBaseUrl(trimRequired(request.getBaseUrl()).replaceAll("/+$", ""));
        channel.setModel(trimRequired(request.getModel()));
        String plainKey = request.getApiKey().trim();
        channel.setApiKeyEncrypted(channelKeyCipher.encrypt(plainKey));
        channel.setApiKeyPreview(channelKeyCipher.preview(plainKey));
        channel.setWeight(request.getWeight() == null ? 100 : request.getWeight());
        channel.setRpm(request.getRpm() == null ? 300 : request.getRpm());
        channel.setConcurrency(request.getConcurrency() == null ? 20 : request.getConcurrency());
        channel.setRetries(request.getRetries() == null ? 2 : request.getRetries());
        channel.setTimeoutSeconds(request.getTimeoutSeconds() == null ? 60 : request.getTimeoutSeconds());
        channel.setEnabled(request.getEnabled() == null ? 1 : request.getEnabled());
        channel.setHealthStatus("HEALTHY");
        modelChannelMapper.insert(channel);
        return toVO(modelChannelMapper.selectById(channel.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ModelChannelVO update(Long id, ModelChannelUpdateRequest request) {
        requireAdmin();
        getChannel(id);
        ModelChannel patch = new ModelChannel();
        patch.setId(id);
        boolean changed = false;

        if (request.getName() != null) {
            patch.setName(trimRequired(request.getName()));
            changed = true;
        }
        if (request.getProvider() != null) {
            patch.setProvider(trimRequired(request.getProvider()));
            changed = true;
        }
        if (request.getBaseUrl() != null) {
            patch.setBaseUrl(trimRequired(request.getBaseUrl()).replaceAll("/+$", ""));
            changed = true;
        }
        if (request.getModel() != null) {
            patch.setModel(trimRequired(request.getModel()));
            changed = true;
        }
        if (StringUtils.hasText(request.getApiKey())) {
            String plainKey = request.getApiKey().trim();
            patch.setApiKeyEncrypted(channelKeyCipher.encrypt(plainKey));
            patch.setApiKeyPreview(channelKeyCipher.preview(plainKey));
            changed = true;
        }
        if (request.getWeight() != null) {
            patch.setWeight(request.getWeight());
            changed = true;
        }
        if (request.getRpm() != null) {
            patch.setRpm(request.getRpm());
            changed = true;
        }
        if (request.getConcurrency() != null) {
            patch.setConcurrency(request.getConcurrency());
            changed = true;
        }
        if (request.getRetries() != null) {
            patch.setRetries(request.getRetries());
            changed = true;
        }
        if (StringUtils.hasText(request.getHealthStatus())) {
            patch.setHealthStatus(request.getHealthStatus().trim().toUpperCase(Locale.ROOT));
            changed = true;
        }
        if (request.getEnabled() != null) {
            patch.setEnabled(request.getEnabled());
            changed = true;
        }
        if (request.getTimeoutSeconds() != null) {
            patch.setTimeoutSeconds(request.getTimeoutSeconds());
            changed = true;
        }
        if (!changed) {
            return toVO(modelChannelMapper.selectById(id));
        }
        modelChannelMapper.updateById(patch);
        return toVO(modelChannelMapper.selectById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        requireAdmin();
        getChannel(id);
        modelChannelMapper.deleteById(id);
    }

    @Override
    public List<ModelOptionVO> listAvailableModels() {
        // 用户端只看到已启用且健康的渠道，不暴露 Key、权重等运维信息。
        Map<String, ModelOptionVO> models = new LinkedHashMap<>();
        for (ModelChannel channel : modelChannelMapper.selectAllActive()) {
            if (!Integer.valueOf(1).equals(channel.getEnabled())
                    || !"HEALTHY".equalsIgnoreCase(channel.getHealthStatus())
                    || !StringUtils.hasText(channel.getModel())) {
                continue;
            }
            models.computeIfAbsent(channel.getModel(), key -> {
                ModelOptionVO option = new ModelOptionVO();
                option.setName(key);
                option.setProvider(channel.getProvider());
                return option;
            });
        }
        return new ArrayList<>(models.values());
    }

    @Override
    public ModelChannel resolveChannel(String model) {
        if (!StringUtils.hasText(model)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        List<ModelChannel> channels = modelChannelMapper.selectAvailableByModel(model.trim());
        if (channels == null || channels.isEmpty()) {
            throw new BusinessException(ResultCode.MODEL_NOT_AVAILABLE);
        }
        int total = channels.stream()
                .mapToInt(item -> item.getWeight() == null || item.getWeight() < 1 ? 1 : item.getWeight())
                .sum();
        int pick = ThreadLocalRandom.current().nextInt(total);
        for (ModelChannel channel : channels) {
            int weight = channel.getWeight() == null || channel.getWeight() < 1 ? 1 : channel.getWeight();
            pick -= weight;
            if (pick < 0) {
                return channel;
            }
        }
        return channels.get(channels.size() - 1);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ModelChannelVO.Stats> stats() {
        requireAdmin();
        List<Map<String, Object>> rows = usageRecordMapper.selectChannelStats(LocalDate.now().atStartOfDay());
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        return rows.stream().map(row -> {
            long calls = longValue(row.get("todayCalls"));
            long success = longValue(row.get("successCalls"));
            ModelChannelVO.Stats stats = new ModelChannelVO.Stats();
            stats.setChannelId(longValue(row.get("channelId")));
            stats.setTodayCalls(calls);
            stats.setAvgLatencyMs(intValue(row.get("avgLatencyMs")));
            stats.setSuccessRate(calls == 0 ? null : BigDecimal.valueOf(success)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(calls), 1, RoundingMode.HALF_UP));
            return stats;
        }).collect(Collectors.toList());
    }

    private long longValue(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    private Integer intValue(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof Number ? ((Number) value).intValue() : null;
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }

    private ModelChannel getChannel(Long id) {
        ModelChannel channel = modelChannelMapper.selectById(id);
        if (channel == null) {
            throw new BusinessException(ResultCode.MODEL_CHANNEL_NOT_FOUND);
        }
        return channel;
    }

    private String trimRequired(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return trimmed;
    }

    private ModelChannelVO toVO(ModelChannel channel) {
        ModelChannelVO vo = new ModelChannelVO();
        vo.setId(channel.getId());
        vo.setName(channel.getName());
        vo.setProvider(channel.getProvider());
        vo.setBaseUrl(channel.getBaseUrl());
        vo.setModel(channel.getModel());
        vo.setApiKeyPreview(channel.getApiKeyPreview());
        vo.setWeight(channel.getWeight());
        vo.setRpm(channel.getRpm() == null ? 300 : channel.getRpm());
        vo.setConcurrency(channel.getConcurrency() == null ? 20 : channel.getConcurrency());
        vo.setRetries(channel.getRetries() == null ? 2 : channel.getRetries());
        vo.setHealthStatus(channel.getHealthStatus());
        vo.setEnabled(channel.getEnabled());
        vo.setTimeoutSeconds(channel.getTimeoutSeconds());
        vo.setCreatedAt(channel.getCreatedAt());
        vo.setUpdatedAt(channel.getUpdatedAt());
        return vo;
    }
}

package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.ModelCatalogSaveRequest;
import com.lingxi.entity.ModelCatalog;
import com.lingxi.mapper.ModelCatalogMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.ModelCatalogService;
import com.lingxi.vo.ModelCatalogVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 模型目录实现。管理端写操作校验管理员角色，用户端只读已上架项。
 */
@Service
@RequiredArgsConstructor
public class ModelCatalogServiceImpl implements ModelCatalogService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> CATEGORIES =
            new HashSet<>(Arrays.asList("chat", "image", "video", "music"));
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ModelCatalogMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public ModelCatalogVO.Paged list(int page, int size, String keyword, String category, Integer enabled) {
        requireAdmin();
        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        String categoryFilter = normalizeCategory(category);
        String like = StringUtils.hasText(keyword) ? escapeLike(keyword.trim()) : null;
        Page<ModelCatalog> result = mapper.selectPage(new Page<>(current, pageSize),
                new LambdaQueryWrapper<ModelCatalog>()
                        .eq(categoryFilter != null, ModelCatalog::getCategory, categoryFilter)
                        .eq(enabled != null, ModelCatalog::getEnabled, enabled)
                        .and(like != null, wrapper -> wrapper
                                .like(ModelCatalog::getName, like)
                                .or().like(ModelCatalog::getModelKey, like)
                                .or().like(ModelCatalog::getVendor, like))
                        .orderByAsc(ModelCatalog::getSort)
                        .orderByAsc(ModelCatalog::getId));
        ModelCatalogVO.Paged vo = new ModelCatalogVO.Paged();
        vo.setList(result.getRecords().stream().map(this::toVO).collect(Collectors.toList()));
        vo.setTotal(result.getTotal());
        vo.setPage((int) current);
        vo.setSize((int) pageSize);
        return vo;
    }

    @Override
    @Transactional(readOnly = true)
    public ModelCatalogVO.Stats stats() {
        requireAdmin();
        List<ModelCatalog> all = mapper.selectList(null);
        ModelCatalogVO.Stats vo = new ModelCatalogVO.Stats();
        vo.setTotal(all.size());
        vo.setEnabled(all.stream().filter(row -> isOn(row.getEnabled())).count());
        vo.setRecommended(all.stream().filter(row -> isOn(row.getRecommended())).count());
        vo.setProviders(all.stream().map(ModelCatalog::getProvider)
                .filter(StringUtils::hasText).distinct().count());
        return vo;
    }

    @Override
    @Transactional(readOnly = true)
    public ModelCatalogVO get(Long id) {
        requireAdmin();
        return toVO(findById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ModelCatalogVO create(ModelCatalogSaveRequest request) {
        requireAdmin();
        ensureKeyAvailable(request.getModelKey(), null);
        ModelCatalog entity = new ModelCatalog();
        applyRequest(entity, request);
        mapper.insert(entity);
        return toVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ModelCatalogVO update(Long id, ModelCatalogSaveRequest request) {
        requireAdmin();
        ModelCatalog entity = findById(id);
        ensureKeyAvailable(request.getModelKey(), id);
        applyRequest(entity, request);
        mapper.updateById(entity);
        return toVO(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        requireAdmin();
        findById(id);
        mapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ModelCatalogVO updateEnabled(Long id, boolean enabled) {
        requireAdmin();
        ModelCatalog entity = findById(id);
        entity.setEnabled(enabled ? 1 : 0);
        mapper.updateById(entity);
        return toVO(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ModelCatalogVO> listEnabledByApp(String appKey) {
        LambdaQueryWrapper<ModelCatalog> wrapper = new LambdaQueryWrapper<ModelCatalog>()
                .eq(ModelCatalog::getEnabled, 1)
                .eq(StringUtils.hasText(appKey), ModelCatalog::getAppKey, appKey == null ? null : appKey.trim())
                .orderByAsc(ModelCatalog::getAppKey)
                .orderByAsc(ModelCatalog::getSort)
                .orderByAsc(ModelCatalog::getId);
        return mapper.selectList(wrapper).stream().map(this::toVO).collect(Collectors.toList());
    }

    private ModelCatalog findById(Long id) {
        ModelCatalog entity = id == null ? null : mapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return entity;
    }

    private void ensureKeyAvailable(String modelKey, Long excludeId) {
        Long count = mapper.selectCount(new LambdaQueryWrapper<ModelCatalog>()
                .eq(ModelCatalog::getModelKey, modelKey)
                .ne(excludeId != null, ModelCatalog::getId, excludeId));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.DATA_CONFLICT.getCode(), "模型标识已存在");
        }
    }

    private void applyRequest(ModelCatalog entity, ModelCatalogSaveRequest request) {
        entity.setModelKey(request.getModelKey().trim());
        entity.setName(request.getName().trim());
        entity.setAppKey(request.getAppKey().trim());
        entity.setVendor(request.getVendor() == null ? "" : request.getVendor().trim());
        entity.setProvider(request.getProvider() == null ? "" : request.getProvider().trim());
        entity.setCategory(request.getCategory().trim().toLowerCase(Locale.ROOT));
        entity.setCapabilities(request.getCapabilities() == null ? ""
                : request.getCapabilities().stream()
                        .filter(StringUtils::hasText)
                        .map(String::trim)
                        .collect(Collectors.joining(",")));
        entity.setUnit(request.getUnit() == null ? "" : request.getUnit().trim());
        entity.setPrice(request.getPrice().setScale(6, RoundingMode.HALF_UP));
        entity.setMultiplier(request.getMultiplier().setScale(2, RoundingMode.HALF_UP));
        entity.setContext(StringUtils.hasText(request.getContext()) ? request.getContext().trim() : "—");
        entity.setDefaultTemp(request.getDefaultTemp() == null ? new BigDecimal("0.7") : request.getDefaultTemp());
        entity.setMaxOutput(request.getMaxOutput() == null ? 8192 : request.getMaxOutput());
        entity.setSort(request.getSort() == null ? 0 : request.getSort());
        entity.setDescription(request.getDescription() == null ? "" : request.getDescription().trim());
        entity.setRecommended(Boolean.TRUE.equals(request.getRecommended()) ? 1 : 0);
        entity.setEnabled(request.getEnabled() == null || request.getEnabled() ? 1 : 0);
    }

    private ModelCatalogVO toVO(ModelCatalog entity) {
        ModelCatalogVO vo = new ModelCatalogVO();
        vo.setId(entity.getId());
        vo.setModelKey(entity.getModelKey());
        vo.setName(entity.getName());
        vo.setAppKey(entity.getAppKey());
        vo.setVendor(entity.getVendor());
        vo.setProvider(entity.getProvider());
        vo.setCategory(entity.getCategory());
        vo.setCapabilities(StringUtils.hasText(entity.getCapabilities())
                ? Arrays.stream(entity.getCapabilities().split(","))
                        .map(String::trim).filter(StringUtils::hasText).collect(Collectors.toList())
                : Collections.emptyList());
        vo.setUnit(entity.getUnit());
        vo.setPrice(entity.getPrice());
        vo.setMultiplier(entity.getMultiplier());
        vo.setContext(entity.getContext());
        vo.setDefaultTemp(entity.getDefaultTemp());
        vo.setMaxOutput(entity.getMaxOutput());
        vo.setSort(entity.getSort());
        vo.setDescription(entity.getDescription());
        vo.setRecommended(isOn(entity.getRecommended()));
        vo.setEnabled(isOn(entity.getEnabled()));
        vo.setUpdatedAt(entity.getUpdatedAt() == null ? "" : entity.getUpdatedAt().format(TIME_FORMATTER));
        return vo;
    }

    private String normalizeCategory(String category) {
        if (!StringUtils.hasText(category)) {
            return null;
        }
        String normalized = category.trim().toLowerCase(Locale.ROOT);
        return CATEGORIES.contains(normalized) ? normalized : null;
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private boolean isOn(Integer value) {
        return value != null && value == 1;
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }
}

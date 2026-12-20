package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.SystemSettingSaveRequest;
import com.lingxi.entity.SystemSetting;
import com.lingxi.mapper.SystemSettingMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.SystemSettingService;
import com.lingxi.vo.SystemSettingVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理端系统设置实现。
 *
 * <p>配置以键值对落库，读写均归一化为强类型视图；运行时策略通过 {@link #getRuntime()} 提供给业务链路，
 * 带短时缓存，保存后失效。</p>
 */
@Service
@RequiredArgsConstructor
public class SystemSettingServiceImpl implements SystemSettingService {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final Map<String, String> DEFAULTS = defaults();

    private static final Map<String, String> CATEGORIES = categories();

    private static final Map<String, String> DESCRIPTIONS = descriptions();

    private static final Set<String> TIMEZONES = new HashSet<>(Arrays.asList(
            "Asia/Shanghai", "UTC", "America/Los_Angeles", "Europe/London"));

    /** 运行时策略缓存有效期：5 秒。配置变更通过 {@link #save} 主动失效，缓存仅用于摊薄读库压力。 */
    private static final long RUNTIME_CACHE_TTL_MS = 5_000L;

    private final SystemSettingMapper settingMapper;

    private volatile CachedRuntime cachedRuntime;

    @Override
    @Transactional(readOnly = true)
    public SystemSettingVO get() {
        requireAdmin();
        return loadSettings();
    }

    @Override
    public SystemSettingVO getRuntime() {
        CachedRuntime snapshot = cachedRuntime;
        long now = System.currentTimeMillis();
        if (snapshot != null && now - snapshot.cachedAt < RUNTIME_CACHE_TTL_MS) {
            return snapshot.value;
        }
        synchronized (this) {
            snapshot = cachedRuntime;
            if (snapshot != null && System.currentTimeMillis() - snapshot.cachedAt < RUNTIME_CACHE_TTL_MS) {
                return snapshot.value;
            }
            SystemSettingVO value;
            try {
                value = loadSettings();
            } catch (RuntimeException ex) {
                // 配置查询异常时放行业务链路：缓存未就绪按「无限制」处理，避免设置表故障拖垮登录/网关。
                return null;
            }
            cachedRuntime = new CachedRuntime(value, System.currentTimeMillis());
            return value;
        }
    }

    private SystemSettingVO loadSettings() {
        List<SystemSetting> rows = settingMapper.selectList(null);
        Map<String, SystemSetting> byKey = rows == null ? Collections.emptyMap() : rows.stream()
                .filter(row -> StringUtils.hasText(row.getSettingKey()))
                .collect(Collectors.toMap(SystemSetting::getSettingKey, row -> row, (left, right) -> left));

        SystemSettingVO vo = new SystemSettingVO();
        vo.setSiteName(text(byKey, "siteName"));
        vo.setSupportEmail(text(byKey, "supportEmail"));
        vo.setAnnouncement(text(byKey, "announcement"));
        vo.setAllowRegister(Boolean.parseBoolean(text(byKey, "allowRegister")));
        vo.setDefaultCredits(number(byKey, "defaultCredits"));
        vo.setMaxRounds(number(byKey, "maxRounds"));
        vo.setDefaultTimezone(text(byKey, "defaultTimezone"));
        vo.setMaxConcurrent(number(byKey, "maxConcurrent"));
        vo.setMaintenance(Boolean.parseBoolean(text(byKey, "maintenance")));
        LocalDateTime updatedAt = rows == null ? null : rows.stream()
                .map(SystemSetting::getUpdatedAt)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);
        vo.setUpdatedAt(updatedAt == null ? "—" : updatedAt.format(TIME_FORMATTER));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SystemSettingVO save(SystemSettingSaveRequest request) {
        requireAdmin();
        validate(request);
        String operator = SecurityUtils.getLoginUser().getUsername();
        if (!StringUtils.hasText(operator)) {
            operator = "管理员";
        }
        LocalDateTime now = LocalDateTime.now();
        for (Map.Entry<String, String> entry : values(request).entrySet()) {
            String key = entry.getKey();
            SystemSetting row = settingMapper.selectOne(new LambdaQueryWrapper<SystemSetting>()
                    .eq(SystemSetting::getSettingKey, key));
            if (row == null) {
                row = new SystemSetting();
                row.setSettingKey(key);
                row.setCategory(CATEGORIES.get(key));
                row.setDescription(DESCRIPTIONS.get(key));
                row.setCreatedAt(now);
            }
            row.setSettingValue(entry.getValue());
            row.setUpdatedBy(operator);
            row.setUpdatedAt(now);
            if (row.getId() == null) {
                settingMapper.insert(row);
            } else {
                settingMapper.updateById(row);
            }
        }
        // 配置变更后立即失效运行时缓存，避免旧策略继续生效一个 TTL 周期。
        cachedRuntime = null;
        return get();
    }

    private void validate(SystemSettingSaveRequest request) {
        if (request == null
                || !StringUtils.hasText(request.getSiteName())
                || request.getSiteName().length() > 32
                || !StringUtils.hasText(request.getSupportEmail())
                || !request.getSupportEmail().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
                || request.getSupportEmail().length() > 64
                || (request.getAnnouncement() != null && request.getAnnouncement().length() > 200)
                || request.getAllowRegister() == null
                || request.getDefaultCredits() == null
                || request.getDefaultCredits() < 0
                || request.getDefaultCredits() > 1000
                || request.getMaxRounds() == null
                || request.getMaxRounds() < 1
                || request.getMaxRounds() > 100
                || !TIMEZONES.contains(request.getDefaultTimezone())
                || request.getMaxConcurrent() == null
                || request.getMaxConcurrent() < 1
                || request.getMaxConcurrent() > 20
                || request.getMaintenance() == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
    }

    private Map<String, String> values(SystemSettingSaveRequest request) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("siteName", request.getSiteName().trim());
        values.put("supportEmail", request.getSupportEmail().trim());
        values.put("announcement", request.getAnnouncement() == null ? "" : request.getAnnouncement().trim());
        values.put("allowRegister", String.valueOf(request.getAllowRegister()));
        values.put("defaultCredits", String.valueOf(request.getDefaultCredits()));
        values.put("maxRounds", String.valueOf(request.getMaxRounds()));
        values.put("defaultTimezone", request.getDefaultTimezone());
        values.put("maxConcurrent", String.valueOf(request.getMaxConcurrent()));
        values.put("maintenance", String.valueOf(request.getMaintenance()));
        return values;
    }

    private String text(Map<String, SystemSetting> rows, String key) {
        SystemSetting row = rows.get(key);
        if (row == null || !StringUtils.hasText(row.getSettingValue())) {
            return DEFAULTS.get(key);
        }
        return row.getSettingValue();
    }

    private int number(Map<String, SystemSetting> rows, String key) {
        String value = text(rows, key);
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return Integer.parseInt(DEFAULTS.get(key));
        }
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }

    private static final class CachedRuntime {
        private final SystemSettingVO value;
        private final long cachedAt;

        private CachedRuntime(SystemSettingVO value, long cachedAt) {
            this.value = value;
            this.cachedAt = cachedAt;
        }
    }

    private static Map<String, String> defaults() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("siteName", "灵犀");
        map.put("supportEmail", "support@lingxi.local");
        map.put("announcement", "欢迎使用灵犀管理后台，当前数据为本地演示数据。");
        map.put("allowRegister", "true");
        map.put("defaultCredits", "2");
        map.put("maxRounds", "50");
        map.put("defaultTimezone", "Asia/Shanghai");
        map.put("maxConcurrent", "3");
        map.put("maintenance", "false");
        return map;
    }

    private static Map<String, String> categories() {
        Map<String, String> map = new HashMap<>();
        for (String key : Arrays.asList("siteName", "supportEmail", "announcement")) {
            map.put(key, "GENERAL");
        }
        for (String key : Arrays.asList("allowRegister", "defaultCredits", "maxRounds", "defaultTimezone")) {
            map.put(key, "REGISTRATION");
        }
        for (String key : Arrays.asList("maxConcurrent", "maintenance")) {
            map.put(key, "RUNTIME");
        }
        return map;
    }

    private static Map<String, String> descriptions() {
        Map<String, String> map = new HashMap<>();
        map.put("siteName", "站点名称");
        map.put("supportEmail", "客服邮箱");
        map.put("announcement", "站点公告");
        map.put("allowRegister", "是否允许新用户注册");
        map.put("defaultCredits", "新用户赠送积分");
        map.put("maxRounds", "默认任务最大轮次");
        map.put("defaultTimezone", "默认时区");
        map.put("maxConcurrent", "单用户并发任务上限");
        map.put("maintenance", "维护模式");
        return map;
    }
}

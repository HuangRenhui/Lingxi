package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.ApplicationSwitchSaveRequest;
import com.lingxi.entity.ApplicationSwitch;
import com.lingxi.mapper.ApplicationSwitchMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.ApplicationSwitchService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 应用与工具开关实现。写操作校验管理员角色；读操作供管理端页面加载开关状态。
 */
@Service
@RequiredArgsConstructor
public class ApplicationSwitchServiceImpl implements ApplicationSwitchService {

    private final ApplicationSwitchMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Boolean> list() {
        requireAdmin();
        List<ApplicationSwitch> rows = mapper.selectList(null);
        Map<String, Boolean> result = new LinkedHashMap<>();
        if (rows != null) {
            for (ApplicationSwitch row : rows) {
                result.put(row.getAppKey(), Integer.valueOf(1).equals(row.getEnabled()));
            }
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(ApplicationSwitchSaveRequest request) {
        requireAdmin();
        String appKey = request.getAppKey().trim();
        boolean enabled = Boolean.TRUE.equals(request.getEnabled());
        ApplicationSwitch existing = mapper.selectOne(new LambdaQueryWrapper<ApplicationSwitch>()
                .eq(ApplicationSwitch::getAppKey, appKey));
        if (existing == null) {
            ApplicationSwitch row = new ApplicationSwitch();
            row.setAppKey(appKey);
            row.setEnabled(enabled ? 1 : 0);
            row.setCreatedAt(LocalDateTime.now());
            row.setUpdatedAt(LocalDateTime.now());
            mapper.insert(row);
            return;
        }
        mapper.update(null, new LambdaUpdateWrapper<ApplicationSwitch>()
                .eq(ApplicationSwitch::getId, existing.getId())
                .set(ApplicationSwitch::getEnabled, enabled ? 1 : 0)
                .set(ApplicationSwitch::getUpdatedAt, LocalDateTime.now()));
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }
}

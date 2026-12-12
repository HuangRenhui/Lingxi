package com.lingxi.service.impl;

import com.lingxi.common.BusinessException;
import com.lingxi.dto.SystemSettingSaveRequest;
import com.lingxi.entity.SystemSetting;
import com.lingxi.mapper.SystemSettingMapper;
import com.lingxi.security.LoginUser;
import com.lingxi.security.SecurityUtils;
import com.lingxi.vo.SystemSettingVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理端系统设置服务回归：鉴权、默认值、参数校验与幂等保存。
 */
@ExtendWith(MockitoExtension.class)
class SystemSettingServiceImplTest {

    @Mock
    private SystemSettingMapper settingMapper;

    @InjectMocks
    private SystemSettingServiceImpl service;

    private static void mockLogin(MockedStatic<SecurityUtils> mocked, String role) {
        mocked.when(SecurityUtils::getLoginUser).thenReturn(new LoginUser(1L, "admin", role));
    }

    private static SystemSettingSaveRequest request() {
        SystemSettingSaveRequest request = new SystemSettingSaveRequest();
        request.setSiteName("灵犀");
        request.setSupportEmail("support@lingxi.local");
        request.setAnnouncement("站点公告");
        request.setAllowRegister(true);
        request.setDefaultCredits(20);
        request.setMaxRounds(30);
        request.setDefaultTimezone("Asia/Shanghai");
        request.setMaxConcurrent(5);
        request.setMaintenance(false);
        return request;
    }

    @Test
    void rejectsNonAdmin() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "USER");
            assertThrows(BusinessException.class, service::get);
            assertThrows(BusinessException.class, () -> service.save(request()));
        }
    }

    @Test
    void returnsDefaultsWhenRowsMissing() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            when(settingMapper.selectList(any())).thenReturn(Collections.emptyList());

            SystemSettingVO result = service.get();

            assertEquals("灵犀", result.getSiteName());
            assertEquals("support@lingxi.local", result.getSupportEmail());
            assertTrue(result.isAllowRegister());
            assertEquals(2, result.getDefaultCredits());
            assertEquals(50, result.getMaxRounds());
            assertEquals("Asia/Shanghai", result.getDefaultTimezone());
            assertEquals(3, result.getMaxConcurrent());
            assertFalse(result.isMaintenance());
        }
    }

    @Test
    void saveInsertsAllKeysWhenMissing() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            when(settingMapper.selectOne(any())).thenReturn(null);
            when(settingMapper.selectList(any())).thenReturn(Collections.emptyList());

            service.save(request());

            verify(settingMapper, times(9)).insert(any(SystemSetting.class));
        }
    }

    @Test
    void rejectsIllegalTimezone() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            SystemSettingSaveRequest invalid = request();
            invalid.setDefaultTimezone("Mars/Base");
            assertThrows(BusinessException.class, () -> service.save(invalid));
        }
    }
}

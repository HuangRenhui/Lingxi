package com.lingxi.service.impl;

import com.lingxi.common.BusinessException;
import com.lingxi.entity.ModelChannel;
import com.lingxi.mapper.ModelChannelMapper;
import com.lingxi.mapper.UsageRecordMapper;
import com.lingxi.security.ChannelKeyCipher;
import com.lingxi.security.LoginUser;
import com.lingxi.security.SecurityUtils;
import com.lingxi.vo.ModelChannelVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 模型渠道服务回归：指标聚合、配置默认值与管理员权限。
 */
@ExtendWith(MockitoExtension.class)
class ModelChannelServiceImplTest {

    @Mock
    private ModelChannelMapper modelChannelMapper;

    @Mock
    private UsageRecordMapper usageRecordMapper;

    @Mock
    private ChannelKeyCipher channelKeyCipher;

    @InjectMocks
    private ModelChannelServiceImpl service;

    private static void mockLogin(MockedStatic<SecurityUtils> mocked, String role) {
        mocked.when(SecurityUtils::getLoginUser).thenReturn(new LoginUser(1L, "admin", role));
    }

    private static Map<String, Object> statRow() {
        Map<String, Object> row = new HashMap<>();
        row.put("channelId", 7L);
        row.put("todayCalls", 10L);
        row.put("successCalls", 8L);
        row.put("avgLatencyMs", 1200);
        return row;
    }

    @Test
    void rejectsNonAdmin() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "USER");
            assertThrows(BusinessException.class, service::stats);
        }
    }

    @Test
    void aggregatesChannelStats() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            when(usageRecordMapper.selectChannelStats(any())).thenReturn(Collections.singletonList(statRow()));

            List<ModelChannelVO.Stats> result = service.stats();

            assertEquals(1, result.size());
            assertEquals(7L, result.get(0).getChannelId());
            assertEquals(10L, result.get(0).getTodayCalls());
            assertEquals(1200, result.get(0).getAvgLatencyMs());
            assertEquals(new BigDecimal("80.0"), result.get(0).getSuccessRate());
        }
    }

    @Test
    void mapsDefaultConfigFields() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            ModelChannel channel = new ModelChannel();
            channel.setId(1L);
            channel.setName("OpenRouter");
            when(modelChannelMapper.selectById(1L)).thenReturn(channel);

            ModelChannelVO result = service.get(1L);

            assertEquals(300, result.getRpm());
            assertEquals(20, result.getConcurrency());
            assertEquals(2, result.getRetries());
        }
    }
}

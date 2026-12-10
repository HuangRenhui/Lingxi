package com.lingxi.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.dto.AdminPaymentChannelRequest;
import com.lingxi.entity.ProviderChannel;
import com.lingxi.mapper.ProviderChannelMapper;
import com.lingxi.security.LoginUser;
import com.lingxi.security.SecurityUtils;
import com.lingxi.vo.AdminPaymentVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理端支付渠道服务回归：鉴权、分页、重复编码与配置校验。
 */
@ExtendWith(MockitoExtension.class)
class AdminPaymentServiceImplTest {

    @Mock
    private ProviderChannelMapper channelMapper;

    @InjectMocks
    private AdminPaymentServiceImpl service;

    private static void mockLogin(MockedStatic<SecurityUtils> mocked, String role) {
        mocked.when(SecurityUtils::getLoginUser).thenReturn(new LoginUser(1L, "admin", role));
    }

    private static AdminPaymentChannelRequest request() {
        AdminPaymentChannelRequest request = new AdminPaymentChannelRequest();
        request.setName("支付宝");
        request.setCode("ALIPAY");
        request.setMerchantId("2088121044820915");
        request.setFeeRate(new BigDecimal("0.6"));
        request.setSettleCycle("T+1");
        request.setCallbackUrl("https://api.lingxi.local/pay/alipay/notify");
        request.setMode("PROD");
        request.setEnabled(true);
        return request;
    }

    @Test
    void rejectsNonAdmin() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "USER");
            assertThrows(BusinessException.class, () -> service.summary(1, 10, null, null, null));
            assertThrows(BusinessException.class, () -> service.create(request()));
            assertThrows(BusinessException.class, () -> service.test(1L));
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test
    void clampsPaginationAndLoadsStats() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            Page<ProviderChannel> page = new Page<>(1, 10);
            page.setRecords(Collections.emptyList());
            page.setTotal(0);
            when(channelMapper.selectPage(any(Page.class), any())).thenReturn(page);
            when(channelMapper.selectPaymentStats(any())).thenReturn(Collections.emptyList());
            when(channelMapper.selectCount(any())).thenReturn(0L);

            AdminPaymentVO result = service.summary(0, 1000, "a%b", "enabled", "prod");

            ArgumentCaptor<Page> captor = ArgumentCaptor.forClass(Page.class);
            verify(channelMapper).selectPage(captor.capture(), any());
            assertEquals(1L, captor.getValue().getCurrent());
            assertEquals(100L, captor.getValue().getSize());
            assertEquals(0, result.getChannels().getList().size());
            assertEquals(BigDecimal.ZERO, result.getStats().getTodayAmount());
        }
    }

    @Test
    void createRejectsDuplicateCode() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            when(channelMapper.selectCount(any())).thenReturn(1L);
            assertThrows(BusinessException.class, () -> service.create(request()));
        }
    }

    @Test
    void testChecksCallbackAddress() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            ProviderChannel channel = new ProviderChannel();
            channel.setId(7L);
            channel.setEnabled(1);
            channel.setMerchantId("2088121044820915");
            channel.setCallbackUrl("ftp://invalid.example.com/notify");
            when(channelMapper.selectById(7L)).thenReturn(channel);

            AdminPaymentVO.TestResult invalid = service.test(7L);
            assertFalse(invalid.isOk());
            assertTrue(invalid.getMessage().contains("回调地址"));

            channel.setCallbackUrl("https://api.lingxi.local/pay/alipay/notify");
            AdminPaymentVO.TestResult valid = service.test(7L);
            assertTrue(valid.isOk());
        }
    }
}

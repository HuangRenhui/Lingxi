package com.lingxi.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.AdminCreditAdjustRequest;
import com.lingxi.entity.SysUser;
import com.lingxi.entity.WalletAccount;
import com.lingxi.entity.WalletTransaction;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.mapper.UserSubscriptionMapper;
import com.lingxi.mapper.WalletAccountMapper;
import com.lingxi.mapper.WalletTransactionMapper;
import com.lingxi.security.LoginUser;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.WalletService;
import com.lingxi.vo.AdminCreditVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理端积分服务回归：鉴权、分页、参数校验与幂等调整。
 */
@ExtendWith(MockitoExtension.class)
class AdminCreditServiceImplTest {

    @Mock
    private WalletAccountMapper walletAccountMapper;

    @Mock
    private WalletTransactionMapper walletTransactionMapper;

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private UserSubscriptionMapper userSubscriptionMapper;

    @Mock
    private WalletService walletService;

    @InjectMocks
    private AdminCreditServiceImpl service;

    private static void mockLogin(MockedStatic<SecurityUtils> mocked, String role) {
        mocked.when(SecurityUtils::getLoginUser).thenReturn(new LoginUser(1L, "admin", role));
    }

    private static Map<String, Object> statsRow() {
        Map<String, Object> row = new HashMap<>();
        row.put("totalCredits", new BigDecimal("1288.500000"));
        row.put("participants", 7L);
        return row;
    }

    private static Map<String, Object> monthlyRow() {
        Map<String, Object> row = new HashMap<>();
        row.put("monthGained", new BigDecimal("260.000000"));
        row.put("monthConsumed", new BigDecimal("36.500000"));
        return row;
    }

    private static AdminCreditAdjustRequest request(String direction) {
        AdminCreditAdjustRequest request = new AdminCreditAdjustRequest();
        request.setUserId(9L);
        request.setDirection(direction);
        request.setAmount(new BigDecimal("10"));
        request.setRemark("活动补发");
        request.setRequestId("req-123");
        return request;
    }

    @Test
    void rejectsNonAdmin() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "USER");
            assertThrows(BusinessException.class, () -> service.summary(1, 10, null, null));
            assertThrows(BusinessException.class, () -> service.adjust(request("ADD")));
        }
    }

    @Test
    void rejectsIllegalType() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            assertThrows(BusinessException.class, () -> service.summary(1, 10, null, "INVALID"));
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test
    void clampsPaginationAndMapsStats() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            Page<WalletAccount> accountPage = new Page<>(1, 10);
            accountPage.setRecords(Collections.emptyList());
            accountPage.setTotal(0);
            Page<WalletTransaction> transactionPage = new Page<>(1, 10);
            transactionPage.setRecords(Collections.emptyList());
            transactionPage.setTotal(0);
            when(walletAccountMapper.selectPage(any(Page.class), any())).thenReturn(accountPage);
            when(walletTransactionMapper.selectPage(any(Page.class), any())).thenReturn(transactionPage);
            when(walletAccountMapper.selectCreditOverview()).thenReturn(statsRow());
            when(walletTransactionMapper.selectMonthlySummary(any())).thenReturn(monthlyRow());

            AdminCreditVO result = service.summary(0, 1000, null, null);

            ArgumentCaptor<Page> captor = ArgumentCaptor.forClass(Page.class);
            verify(walletAccountMapper).selectPage(captor.capture(), any());
            assertEquals(1L, captor.getValue().getCurrent());
            assertEquals(100L, captor.getValue().getSize());
            assertEquals(0, result.getAccounts().getList().size());
            assertEquals(new BigDecimal("1288.500000"), result.getStats().getTotalCredits());
            assertEquals(7L, result.getStats().getParticipants());
            assertEquals(new BigDecimal("260.000000"), result.getStats().getMonthGained());
            assertEquals(new BigDecimal("36.500000"), result.getStats().getMonthConsumed());
        }
    }

    @Test
    void adjustAddUsesRequestIdAsIdempotencyKey() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            SysUser target = new SysUser();
            target.setId(9L);
            target.setUsername("chenyu");
            target.setNickname("陈屿");
            when(sysUserMapper.selectById(9L)).thenReturn(target);

            WalletTransaction record = new WalletTransaction();
            record.setId(1L);
            record.setUserId(9L);
            record.setType("ADJUST");
            record.setAmount(new BigDecimal("10.000000"));
            record.setBalance(new BigDecimal("138.500000"));
            record.setNote("管理员调整（admin）：活动补发");
            record.setCreatedAt(LocalDateTime.of(2026, 12, 7, 9, 30));
            when(walletTransactionMapper.selectOne(any())).thenReturn(record);

            AdminCreditVO.Transaction result = service.adjust(request("add"));

            verify(walletService).ensureAccount(9L);
            verify(walletService).credit(eq(9L), eq(new BigDecimal("10.000000")), eq("ADJUST"),
                    anyString(), eq("ADJUST-req-123"));
            assertEquals("admin", result.getOperator());
            assertEquals("陈屿", result.getUser());
            assertEquals(new BigDecimal("10.000000"), result.getAmount());
        }
    }

    @Test
    void adjustRejectsIllegalDirectionAndShortfall() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            SysUser target = new SysUser();
            target.setId(9L);
            target.setUsername("chenyu");
            when(sysUserMapper.selectById(9L)).thenReturn(target);

            assertThrows(BusinessException.class, () -> service.adjust(request("SIDEWAYS")));
            when(walletService.debit(eq(9L), any(), eq("ADJUST"), anyString(), anyString()))
                    .thenThrow(new BusinessException(ResultCode.INSUFFICIENT_BALANCE));
            assertThrows(BusinessException.class, () -> service.adjust(request("DEDUCT")));
        }
    }
}

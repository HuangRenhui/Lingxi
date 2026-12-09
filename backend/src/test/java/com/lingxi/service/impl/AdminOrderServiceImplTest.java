package com.lingxi.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.entity.BizOrder;
import com.lingxi.mapper.BizOrderMapper;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.security.LoginUser;
import com.lingxi.security.SecurityUtils;
import com.lingxi.vo.AdminOrderListVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理端订单查询回归：鉴权、参数白名单、分页钳制与统计映射。
 */
@ExtendWith(MockitoExtension.class)
class AdminOrderServiceImplTest {

    @Mock
    private BizOrderMapper orderMapper;

    @Mock
    private SysUserMapper sysUserMapper;

    @InjectMocks
    private AdminOrderServiceImpl service;

    private static void mockLogin(MockedStatic<SecurityUtils> mocked, String role) {
        mocked.when(SecurityUtils::getLoginUser).thenReturn(new LoginUser(1L, "admin", role));
    }

    private static Page<BizOrder> emptyPage() {
        Page<BizOrder> page = new Page<>(1, 10);
        page.setRecords(Collections.emptyList());
        page.setTotal(0);
        return page;
    }

    private static Map<String, Object> statsRow() {
        Map<String, Object> row = new HashMap<>();
        row.put("total", 5L);
        row.put("paidAmount", new BigDecimal("276.400000"));
        row.put("pending", 1L);
        row.put("refunded", 0L);
        return row;
    }

    @Test
    void rejectsNonAdmin() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "USER");
            assertThrows(BusinessException.class,
                    () -> service.list(1, 10, null, null, null, null));
        }
    }

    @Test
    void rejectsIllegalEnum() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            assertThrows(BusinessException.class,
                    () -> service.list(1, 10, "INVALID", null, null, null));
            assertThrows(BusinessException.class,
                    () -> service.list(1, 10, null, "INVALID", null, null));
            assertThrows(BusinessException.class,
                    () -> service.list(1, 10, null, null, "INVALID", null));
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test
    void clampsPaginationAndMapsStats() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            when(orderMapper.selectPage(any(Page.class), any())).thenReturn(emptyPage());
            when(orderMapper.selectStats(any())).thenReturn(statsRow());

            AdminOrderListVO result = service.list(0, 1000, null, null, null, null);

            ArgumentCaptor<Page> captor = ArgumentCaptor.forClass(Page.class);
            verify(orderMapper).selectPage(captor.capture(), any());
            assertEquals(1L, captor.getValue().getCurrent());
            assertEquals(100L, captor.getValue().getSize());
            assertEquals(0, result.getList().size());
            assertEquals(5L, result.getStats().getTotal());
            assertEquals(new BigDecimal("276.400000"), result.getStats().getPaidAmount());
            assertEquals(1L, result.getStats().getPending());
            assertEquals(0L, result.getStats().getRefunded());
        }
    }

    @Test
    void escapesLikeWildcards() {
        String escaped = ReflectionTestUtils.invokeMethod(service, "escapeLike", "%_\\x");
        assertEquals("\\%\\_\\\\x", escaped);
    }
}

package com.lingxi.service.impl;

import com.lingxi.common.BusinessException;
import com.lingxi.dto.AdminReferralRuleSaveRequest;
import com.lingxi.entity.ReferralRelation;
import com.lingxi.mapper.ReferralRelationMapper;
import com.lingxi.mapper.ReferralRuleMapper;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.security.LoginUser;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.WalletService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理端推荐服务回归：鉴权、发放幂等、状态机与规则校验。
 */
@ExtendWith(MockitoExtension.class)
class AdminReferralServiceImplTest {

    @Mock
    private ReferralRelationMapper relationMapper;

    @Mock
    private ReferralRuleMapper ruleMapper;

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private WalletService walletService;

    @InjectMocks
    private AdminReferralServiceImpl service;

    private static void mockLogin(MockedStatic<SecurityUtils> mocked, String role) {
        mocked.when(SecurityUtils::getLoginUser).thenReturn(new LoginUser(1L, "admin", role));
    }

    private static ReferralRelation relation(String status) {
        ReferralRelation relation = new ReferralRelation();
        relation.setId(7L);
        relation.setInviterUserId(1L);
        relation.setInviteeUserId(2L);
        relation.setStatus(status);
        relation.setReward(new BigDecimal("20"));
        return relation;
    }

    private static AdminReferralRuleSaveRequest rules() {
        AdminReferralRuleSaveRequest request = new AdminReferralRuleSaveRequest();
        request.setEnabled(true);
        request.setInviterReward(new BigDecimal("20"));
        request.setInviteeReward(new BigDecimal("10"));
        request.setCondition("FIRST_PAY");
        request.setValidDays(30);
        request.setMaxInvites(50);
        request.setLinkDomain("https://lingxi.ai/invite");
        request.setPosterEnabled(true);
        return request;
    }

    @Test
    void rejectsNonAdmin() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "USER");
            assertThrows(BusinessException.class, () -> service.summary(1, 10, null, null));
            assertThrows(BusinessException.class, () -> service.grant(7L));
            assertThrows(BusinessException.class, () -> service.saveRules(rules()));
        }
    }

    @Test
    void grantUsesIdempotentBizNo() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            when(relationMapper.selectById(7L)).thenReturn(relation("PENDING"));

            service.grant(7L);

            verify(walletService).credit(eq(1L), eq(new BigDecimal("20")), eq("REWARD"),
                    anyString(), eq("REFERRAL-7"));
        }
    }

    @Test
    void repeatedGrantDoesNotCreditAgain() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            when(relationMapper.selectById(7L)).thenReturn(relation("GRANTED"));

            service.grant(7L);

            verify(walletService, never()).credit(any(), any(), anyString(), anyString(), anyString());
        }
    }

    @Test
    void voidRejectsGrantedRecord() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            when(relationMapper.selectById(7L)).thenReturn(relation("GRANTED"));
            assertThrows(BusinessException.class, () -> service.voidRecord(7L));
        }
    }

    @Test
    void rulesRejectZeroRewards() {
        try (MockedStatic<SecurityUtils> mocked = mockStatic(SecurityUtils.class)) {
            mockLogin(mocked, "ADMIN");
            AdminReferralRuleSaveRequest invalid = rules();
            invalid.setInviterReward(BigDecimal.ZERO);
            invalid.setInviteeReward(BigDecimal.ZERO);
            assertThrows(BusinessException.class, () -> service.saveRules(invalid));
        }
    }
}

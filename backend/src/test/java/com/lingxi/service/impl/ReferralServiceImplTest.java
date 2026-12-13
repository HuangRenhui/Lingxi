package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lingxi.common.BusinessException;
import com.lingxi.entity.ReferralRelation;
import com.lingxi.entity.ReferralRule;
import com.lingxi.entity.ReferralWithdrawal;
import com.lingxi.entity.SysUser;
import com.lingxi.mapper.ReferralRelationMapper;
import com.lingxi.mapper.ReferralRuleMapper;
import com.lingxi.mapper.ReferralWithdrawalMapper;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.service.WalletService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 推荐关系生成、首充发奖与提现的单测。
 */
@ExtendWith(MockitoExtension.class)
class ReferralServiceImplTest {

    @Mock
    private ReferralRelationMapper relationMapper;
    @Mock
    private ReferralRuleMapper ruleMapper;
    @Mock
    private ReferralWithdrawalMapper withdrawalMapper;
    @Mock
    private SysUserMapper sysUserMapper;
    @Mock
    private WalletService walletService;

    @InjectMocks
    private ReferralServiceImpl service;

    @Test
    void bindOnRegisterCreatesPendingRelation() {
        SysUser inviter = new SysUser();
        inviter.setId(1L);
        inviter.setUsername("alice@example.com");
        inviter.setStatus(1);
        when(sysUserMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(inviter);
        when(relationMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        when(ruleMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(rule());

        service.bindOnRegister(2L, "alice@example.com", "邀请链接");

        ArgumentCaptor<ReferralRelation> captor = ArgumentCaptor.forClass(ReferralRelation.class);
        verify(relationMapper).insert(captor.capture());
        ReferralRelation saved = captor.getValue();
        assertEquals(1L, saved.getInviterUserId());
        assertEquals(2L, saved.getInviteeUserId());
        assertEquals("PENDING", saved.getStatus());
        assertEquals(0, new BigDecimal("20").compareTo(saved.getReward()));
        assertEquals("邀请链接", saved.getChannel());
    }

    @Test
    void bindOnRegisterIgnoresUnknownInviteCode() {
        when(sysUserMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);

        service.bindOnRegister(2L, "nobody@example.com", "邀请链接");

        verify(relationMapper, never()).insert(any(ReferralRelation.class));
    }

    @Test
    void firstPayGrantsBothSidesWithDistinctBizNo() {
        ReferralRelation relation = new ReferralRelation();
        relation.setId(7L);
        relation.setInviteeUserId(2L);
        relation.setStatus("PENDING");
        relation.setReward(new BigDecimal("20"));
        relation.setPaidOut(0);
        when(relationMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(relation);
        when(ruleMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(rule());

        service.grantOnFirstPay(2L, new BigDecimal("168"), "ORDER-1");

        assertEquals("GRANTED", relation.getStatus());
        assertEquals(0, new BigDecimal("168").compareTo(relation.getPaidAmount()));
        assertEquals("REFERRAL-7", relation.getBizNo());
        verify(walletService).ensureAccount(2L);
        verify(walletService).credit(eq(2L), eq(new BigDecimal("10")), eq("REWARD"),
                anyString(), eq("REFERRAL-FIRSTPAY-7"));
        verify(relationMapper).updateById(relation);
    }

    @Test
    void firstPaySkipsWhenNoPendingRelation() {
        when(relationMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);

        service.grantOnFirstPay(2L, new BigDecimal("168"), "ORDER-1");

        verify(walletService, never()).credit(any(), any(), any(), anyString(), anyString());
    }

    @Test
    void withdrawCreditsWalletAndMarksRelationsPaidOut() {
        ReferralRelation relation = new ReferralRelation();
        relation.setId(7L);
        relation.setReward(new BigDecimal("20"));
        relation.setPaidOut(0);
        when(relationMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(Collections.singletonList(relation));

        BigDecimal result = service.withdraw(1L, null);

        assertEquals(0, new BigDecimal("20").compareTo(result));
        verify(walletService).ensureAccount(1L);
        verify(walletService).credit(eq(1L), eq(new BigDecimal("20")), eq("REWARD"),
                anyString(), startsWith("REFERRAL-WITHDRAW-1-"));
        verify(withdrawalMapper).insert(any(ReferralWithdrawal.class));
        assertEquals(1, relation.getPaidOut());
    }

    @Test
    void withdrawRejectsWhenNothingPending() {
        when(relationMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(Collections.emptyList());

        assertThrows(BusinessException.class, () -> service.withdraw(1L, null));
        verify(walletService, never()).credit(any(), any(), any(), anyString(), anyString());
    }

    private ReferralRule rule() {
        ReferralRule rule = new ReferralRule();
        rule.setEnabled(1);
        rule.setInviterReward(new BigDecimal("20"));
        rule.setInviteeReward(new BigDecimal("10"));
        rule.setRewardCondition("FIRST_PAY");
        rule.setMaxInvites(50);
        rule.setLinkDomain("https://lingxi.ai/invite");
        return rule;
    }
}

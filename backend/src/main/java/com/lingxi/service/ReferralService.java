package com.lingxi.service;

import com.lingxi.vo.ReferralOverviewVO;

import java.math.BigDecimal;

/**
 * 推荐关系与收益服务（用户侧与支付回调共用）。
 */
public interface ReferralService {

    /**
     * 注册成功后绑定邀请关系。邀请码非法、重复绑定、规则关闭或超过邀请上限时静默跳过。
     */
    void bindOnRegister(Long inviteeUserId, String inviteCode, String channel);

    /**
     * 首充成功后发放奖励：邀请人奖励置为待提现，被邀请人奖励直接入钱包。
     */
    void grantOnFirstPay(Long userId, BigDecimal amount, String orderNo);

    /**
     * 用户端推荐收益概览（含第一页明细）。
     */
    ReferralOverviewVO overview(Long userId, int page, int size);

    /**
     * 用户端推荐明细分页。
     */
    ReferralOverviewVO.Paged<ReferralOverviewVO.Record> records(Long userId, int page, int size);

    /**
     * 提现全部待提现奖励到钱包，返回提现金额。
     */
    BigDecimal withdraw(Long userId, BigDecimal requestedAmount);
}

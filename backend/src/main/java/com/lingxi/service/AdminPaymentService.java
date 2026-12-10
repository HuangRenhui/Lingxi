package com.lingxi.service;

import com.lingxi.dto.AdminPaymentChannelRequest;
import com.lingxi.vo.AdminPaymentVO;

/**
 * 管理端支付渠道服务。
 */
public interface AdminPaymentService {

    /**
     * 分页查询支付渠道，并附带平台交易统计。
     */
    AdminPaymentVO summary(int page, int size, String keyword, String status, String mode);

    /**
     * 接入新支付渠道。
     */
    AdminPaymentVO.Channel create(AdminPaymentChannelRequest request);

    /**
     * 更新已有支付渠道配置。
     */
    AdminPaymentVO.Channel update(Long id, AdminPaymentChannelRequest request);

    /**
     * 校验渠道配置完整性，不发起外部支付请求。
     */
    AdminPaymentVO.TestResult test(Long id);
}

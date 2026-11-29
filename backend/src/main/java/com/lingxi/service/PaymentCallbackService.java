package com.lingxi.service;

import com.lingxi.dto.PaymentCallbackRequest;

/**
 * 支付渠道回调服务。
 */
public interface PaymentCallbackService {

    /** 处理支付成功或退款成功回调，重复回调保持幂等。 */
    void handle(PaymentCallbackRequest request);
}

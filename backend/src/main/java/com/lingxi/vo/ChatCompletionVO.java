package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 非流式模型对话响应。
 */
@Data
@Schema(description = "模型对话结果")
public class ChatCompletionVO {

    private String requestId;

    private String model;

    private Long channelId;

    private String content;

    private ChatUsageVO usage;

    /** 本次实际扣减积分 */
    private BigDecimal chargeCredits;

    /** 扣费后的钱包余额 */
    private BigDecimal balance;

    private Integer durationMs;
}

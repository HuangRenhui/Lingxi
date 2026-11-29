package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 支付渠道回调请求。
 */
@Data
@Schema(description = "支付/退款回调请求")
public class PaymentCallbackRequest {

    @NotBlank(message = "订单号不能为空")
    @Schema(description = "平台订单号")
    private String orderNo;

    @NotBlank(message = "回调事件不能为空")
    @Pattern(regexp = "PAY_SUCCESS|REFUND_SUCCESS", message = "回调事件仅支持 PAY_SUCCESS/REFUND_SUCCESS")
    @Schema(description = "回调事件：PAY_SUCCESS / REFUND_SUCCESS")
    private String event;

    @DecimalMin(value = "0.000001", message = "回调金额必须大于 0")
    @Schema(description = "回调金额（积分）")
    private BigDecimal amount;

    @Schema(description = "渠道交易号，仅用于流水备注")
    private String transactionId;

    /**
     * 秒级 Unix 时间戳。字段位于签名覆盖的 body 内，篡改会导致验签失败；
     * 提供后额外校验时间窗（±5 分钟），未提供时保持向后兼容。
     */
    @Schema(description = "回调时间戳（秒级 Unix 时间），可选；提供后校验 ±5 分钟")
    private Long timestamp;

    /**
     * 一次性随机串。提供后由 Redis 做 10 分钟去重，
     * 防止「签名完全合法但被原样重放」的请求重复入账。
     */
    @Schema(description = "一次性随机串，可选；提供后 10 分钟内不可重复")
    private String nonce;
}

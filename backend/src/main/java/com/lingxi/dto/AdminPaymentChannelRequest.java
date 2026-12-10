package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 管理端支付渠道接入与配置请求。
 */
@Data
@Schema(description = "支付渠道配置请求")
public class AdminPaymentChannelRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 渠道名称 */
    @NotBlank(message = "渠道名称不能为空")
    @Size(max = 64, message = "渠道名称不能超过 64 字")
    private String name;

    /** 渠道标识，与订单 pay_method 对应 */
    @NotBlank(message = "渠道标识不能为空")
    @Pattern(regexp = "^[A-Z0-9_]{2,32}$", message = "渠道标识只能包含大写字母、数字与下划线")
    private String code;

    /** 商户号 */
    @Size(max = 64, message = "商户号不能超过 64 字")
    private String merchantId;

    /** 费率（%） */
    @NotNull(message = "费率不能为空")
    @DecimalMin(value = "0", message = "费率不能小于 0")
    @DecimalMax(value = "100", message = "费率不能大于 100")
    private BigDecimal feeRate;

    /** 结算周期：即时到账 / T+1 / T+3 / T+7 */
    @Size(max = 16, message = "结算周期不能超过 16 字")
    private String settleCycle;

    /** 支付回调地址 */
    @Size(max = 255, message = "回调地址不能超过 255 字")
    private String callbackUrl;

    /** 支付环境：PROD / SANDBOX */
    @NotBlank(message = "支付环境不能为空")
    @Pattern(regexp = "^(PROD|SANDBOX)$", message = "支付环境只能是 PROD 或 SANDBOX")
    private String mode;

    /** 是否启用 */
    private Boolean enabled;
}

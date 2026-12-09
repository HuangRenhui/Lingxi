package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 管理端积分调整请求。
 */
@Data
@Schema(description = "积分调整请求")
public class AdminCreditAdjustRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 目标用户 ID */
    @NotNull(message = "用户不能为空")
    private Long userId;

    /** 调整方向：ADD / DEDUCT */
    @NotBlank(message = "调整方式不能为空")
    private String direction;

    /** 积分数量，必须大于 0 */
    @NotNull(message = "积分数量不能为空")
    @DecimalMin(value = "0.000001", message = "积分数量必须大于 0")
    private BigDecimal amount;

    /** 备注，最长 100 字 */
    private String remark;

    /** 客户端幂等键，重复提交不会重复入账 */
    private String requestId;
}

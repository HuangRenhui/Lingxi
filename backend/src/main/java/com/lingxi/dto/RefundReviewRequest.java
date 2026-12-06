package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 退款审核请求。
 */
@Data
@Schema(description = "退款审核")
public class RefundReviewRequest {

    /** 审核结果：APPROVED 通过 / REJECTED 驳回 */
    @NotBlank(message = "审核结果不能为空")
    @Pattern(regexp = "APPROVED|REJECTED", message = "审核结果仅支持 APPROVED / REJECTED")
    @Schema(description = "审核结果", example = "APPROVED")
    private String status;

    /** 退款说明或驳回原因，驳回时必填 */
    @Size(max = 255, message = "审核备注不能超过 255 个字符")
    @Schema(description = "审核备注", example = "重复购买，原路退回")
    private String note;
}

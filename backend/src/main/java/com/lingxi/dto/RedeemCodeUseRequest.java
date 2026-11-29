package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "用户使用兑换码请求")
public class RedeemCodeUseRequest {

    @NotBlank(message = "请输入兑换码")
    @Size(max = 32, message = "兑换码不能超过 32 个字符")
    @Schema(description = "兑换码", example = "LX-ABC234")
    private String code;
}

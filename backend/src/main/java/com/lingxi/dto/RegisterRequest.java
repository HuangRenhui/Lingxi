package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 用户注册请求。邮箱作为账号名，邀请码为邀请人的用户名。
 */
@Data
@Schema(description = "用户注册请求")
public class RegisterRequest {

    @NotBlank(message = "邮箱不能为空")
    @Email(message = "邮箱格式不正确")
    @Size(max = 64, message = "邮箱长度不能超过 64")
    @Schema(description = "邮箱，同时作为登录账号", example = "user@example.com")
    private String email;

    @NotBlank(message = "验证码不能为空")
    @Size(min = 6, max = 6, message = "验证码为 6 位数字")
    @Schema(description = "邮箱验证码", example = "123456")
    private String code;

    @NotBlank(message = "密码不能为空")
    @Size(min = 12, max = 64, message = "密码长度需在 12 到 64 之间")
    @Schema(description = "登录密码")
    private String password;

    @Schema(description = "邀请码（邀请人用户名），可不传", example = "alice@example.com")
    private String inviteCode;

    @Schema(description = "邀请渠道，可不传", example = "邀请链接")
    private String channel;
}

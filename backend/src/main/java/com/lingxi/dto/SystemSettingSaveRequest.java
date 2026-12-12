package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 管理端系统设置保存请求。
 */
@Data
@Schema(description = "系统设置保存请求")
public class SystemSettingSaveRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 站点名称 */
    @NotBlank(message = "站点名称不能为空")
    @Size(max = 32, message = "站点名称不能超过 32 字")
    private String siteName;

    /** 客服邮箱 */
    @NotBlank(message = "客服邮箱不能为空")
    @Email(message = "客服邮箱格式不正确")
    @Size(max = 64, message = "客服邮箱不能超过 64 字")
    private String supportEmail;

    /** 站点公告 */
    @Size(max = 200, message = "站点公告不能超过 200 字")
    private String announcement;

    /** 是否允许新用户注册 */
    @NotNull(message = "注册开关不能为空")
    private Boolean allowRegister;

    /** 新用户赠送积分 */
    @NotNull(message = "赠送积分不能为空")
    @Min(value = 0, message = "赠送积分不能小于 0")
    @Max(value = 1000, message = "赠送积分不能大于 1000")
    private Integer defaultCredits;

    /** 默认任务最大轮次 */
    @NotNull(message = "最大轮次不能为空")
    @Min(value = 1, message = "最大轮次不能小于 1")
    @Max(value = 100, message = "最大轮次不能大于 100")
    private Integer maxRounds;

    /** 默认时区 */
    @NotBlank(message = "默认时区不能为空")
    @Pattern(regexp = "^(Asia/Shanghai|UTC|America/Los_Angeles|Europe/London)$",
            message = "默认时区不在支持列表中")
    private String defaultTimezone;

    /** 单用户并发任务上限 */
    @NotNull(message = "并发上限不能为空")
    @Min(value = 1, message = "并发上限不能小于 1")
    @Max(value = 20, message = "并发上限不能大于 20")
    private Integer maxConcurrent;

    /** 维护模式 */
    @NotNull(message = "维护模式不能为空")
    private Boolean maintenance;
}

package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 管理端补录用量记录请求。
 *
 * <p>仅用于导入历史数据或修正缺失记录；正常用量由模型网关在调用完成后写入。</p>
 */
@Data
@Schema(description = "补录用量记录")
public class UsageRecordCreateRequest {

    @NotNull(message = "用户不能为空")
    @Schema(description = "调用用户 ID", example = "1")
    private Long userId;

    @Size(max = 64, message = "请求幂等键不能超过 64 个字符")
    @Schema(description = "请求幂等键，留空时由服务端生成", example = "MANUAL-20261127-0001")
    private String requestId;

    @NotBlank(message = "服务类型不能为空")
    @Size(max = 16, message = "服务类型不能超过 16 个字符")
    @Schema(description = "服务类型：CHAT / IMAGE / VIDEO / MUSIC", example = "CHAT")
    private String service;

    @NotBlank(message = "接口操作不能为空")
    @Size(max = 64, message = "接口操作不能超过 64 个字符")
    @Schema(description = "接口操作", example = "chat/completions")
    private String operation;

    @NotBlank(message = "模型不能为空")
    @Size(max = 128, message = "模型不能超过 128 个字符")
    @Schema(description = "模型标识", example = "gpt-4o")
    private String model;

    @Min(value = 100, message = "状态码必须在 100-599 之间")
    @Max(value = 599, message = "状态码必须在 100-599 之间")
    @Schema(description = "上游状态码，默认 200", example = "200")
    private Integer statusCode;

    @Min(value = 0, message = "耗时不能为负数")
    @Schema(description = "耗时（毫秒）", example = "1200")
    private Integer durationMs;

    @Min(value = 0, message = "输入 tokens 不能为负数")
    @Schema(description = "输入 tokens", example = "300")
    private Integer inputTokens;

    @Min(value = 0, message = "输出 tokens 不能为负数")
    @Schema(description = "输出 tokens", example = "120")
    private Integer outputTokens;

    @Min(value = 0, message = "缓存输入 tokens 不能为负数")
    @Schema(description = "缓存输入 tokens", example = "0")
    private Integer cachedTokens;

    @DecimalMin(value = "0", message = "计费量不能为负数")
    @Schema(description = "非对话类计费量", example = "0")
    private BigDecimal unitCount;

    @DecimalMin(value = "0", message = "成本不能为负数")
    @Schema(description = "上游成本（积分）", example = "0.12")
    private BigDecimal costAmount;

    @DecimalMin(value = "0", message = "扣减积分不能为负数")
    @Schema(description = "用户扣减积分", example = "0.20")
    private BigDecimal chargeCredits;

    @DecimalMin(value = "0", message = "扣后余额不能为负数")
    @Schema(description = "扣费后余额", example = "99.80")
    private BigDecimal balanceAfter;

    @Schema(description = "实际命中的渠道 ID", example = "1")
    private Long channelId;

    @Size(max = 255, message = "失败原因不能超过 255 个字符")
    @Schema(description = "失败原因摘要")
    private String errorMessage;

    @Schema(description = "调用时间，缺省为当前时间", example = "2026-11-27 10:00:00")
    private LocalDateTime createdAt;
}

package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 模型对话请求。
 */
@Data
@Schema(description = "模型对话请求")
public class ChatRequest {

    @NotBlank(message = "模型不能为空")
    @Size(max = 128, message = "模型标识不能超过 128 个字符")
    @Schema(description = "上游模型标识", example = "openai/gpt-4o-mini")
    private String model;

    @Valid
    @NotEmpty(message = "消息列表不能为空")
    @Size(max = 30, message = "单轮最多携带 30 条消息")
    @Schema(description = "对话消息列表")
    private List<ChatMessageRequest> messages;

    @Size(max = 64, message = "应用标识不能超过 64 个字符")
    @Schema(description = "调用方应用标识，用于匹配计费规则", example = "chatgpt")
    private String app;

    @Size(max = 64, message = "请求 ID 不能超过 64 个字符")
    @Schema(description = "幂等请求 ID，留空由服务端生成")
    private String requestId;

    @Schema(description = "是否使用 SSE 流式返回", example = "false")
    private Boolean stream;

    @DecimalMin(value = "0", message = "temperature 不能小于 0")
    @DecimalMax(value = "2", message = "temperature 不能大于 2")
    @Schema(description = "采样温度")
    private BigDecimal temperature;

    @Min(value = 1, message = "maxTokens 不能小于 1")
    @Max(value = 8192, message = "maxTokens 不能大于 8192")
    @Schema(description = "最大输出 tokens")
    private Integer maxTokens;
}

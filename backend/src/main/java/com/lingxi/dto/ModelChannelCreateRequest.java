package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新建模型渠道请求。
 */
@Data
@Schema(description = "新建模型渠道")
public class ModelChannelCreateRequest {

    @NotBlank(message = "渠道名称不能为空")
    @Size(max = 64, message = "渠道名称不能超过 64 个字符")
    @Schema(description = "渠道名称", example = "OpenRouter 主渠道")
    private String name;

    @NotBlank(message = "上游服务商不能为空")
    @Size(max = 64, message = "上游服务商不能超过 64 个字符")
    @Schema(description = "上游服务商", example = "OpenRouter")
    private String provider;

    @NotBlank(message = "接口地址不能为空")
    @Size(max = 255, message = "接口地址不能超过 255 个字符")
    @Pattern(regexp = "^https?://.+", message = "接口地址必须以 http:// 或 https:// 开头")
    @Schema(description = "OpenAI 兼容接口根地址", example = "https://openrouter.ai/api/v1")
    private String baseUrl;

    @NotBlank(message = "上游模型标识不能为空")
    @Size(max = 128, message = "上游模型标识不能超过 128 个字符")
    @Schema(description = "上游模型标识", example = "openai/gpt-4o-mini")
    private String model;

    @NotBlank(message = "上游 Key 不能为空")
    @Size(max = 512, message = "上游 Key 不能超过 512 个字符")
    @Schema(description = "上游 API Key，仅创建时写入，后续不可读回")
    private String apiKey;

    @Min(value = 1, message = "权重不能小于 1")
    @Max(value = 1000, message = "权重不能大于 1000")
    @Schema(description = "路由权重", example = "100")
    private Integer weight;

    @Min(value = 10, message = "RPM 不能小于 10")
    @Max(value = 10000, message = "RPM 不能大于 10000")
    @Schema(description = "每分钟请求数配置，一期仅保存与展示", example = "300")
    private Integer rpm;

    @Min(value = 1, message = "并发不能小于 1")
    @Max(value = 500, message = "并发不能大于 500")
    @Schema(description = "最大并发配置，一期仅保存与展示", example = "20")
    private Integer concurrency;

    @Min(value = 0, message = "重试次数不能小于 0")
    @Max(value = 5, message = "重试次数不能大于 5")
    @Schema(description = "失败重试配置，一期仅保存与展示", example = "2")
    private Integer retries;

    @Min(value = 5, message = "超时不能小于 5 秒")
    @Max(value = 300, message = "超时不能大于 300 秒")
    @Schema(description = "上游调用超时（秒）", example = "60")
    private Integer timeoutSeconds;

    @Min(value = 0, message = "启用状态仅支持 0 或 1")
    @Max(value = 1, message = "启用状态仅支持 0 或 1")
    @Schema(description = "启用：1 是 / 0 否", example = "1")
    private Integer enabled;
}

package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 更新模型渠道请求，字段为空表示不修改。
 */
@Data
@Schema(description = "更新模型渠道")
public class ModelChannelUpdateRequest {

    @Size(max = 64, message = "渠道名称不能超过 64 个字符")
    @Schema(description = "渠道名称")
    private String name;

    @Size(max = 64, message = "上游服务商不能超过 64 个字符")
    @Schema(description = "上游服务商")
    private String provider;

    @Size(max = 255, message = "接口地址不能超过 255 个字符")
    @Pattern(regexp = "^https?://.+", message = "接口地址必须以 http:// 或 https:// 开头")
    @Schema(description = "OpenAI 兼容接口根地址")
    private String baseUrl;

    @Size(max = 128, message = "上游模型标识不能超过 128 个字符")
    @Schema(description = "上游模型标识")
    private String model;

    @Size(max = 512, message = "上游 Key 不能超过 512 个字符")
    @Schema(description = "新的上游 API Key，留空表示不更换")
    private String apiKey;

    @Min(value = 1, message = "权重不能小于 1")
    @Max(value = 1000, message = "权重不能大于 1000")
    @Schema(description = "路由权重")
    private Integer weight;

    @Min(value = 10, message = "RPM 不能小于 10")
    @Max(value = 10000, message = "RPM 不能大于 10000")
    @Schema(description = "每分钟请求数配置，一期仅保存与展示")
    private Integer rpm;

    @Min(value = 1, message = "并发不能小于 1")
    @Max(value = 500, message = "并发不能大于 500")
    @Schema(description = "最大并发配置，一期仅保存与展示")
    private Integer concurrency;

    @Min(value = 0, message = "重试次数不能小于 0")
    @Max(value = 5, message = "重试次数不能大于 5")
    @Schema(description = "失败重试配置，一期仅保存与展示")
    private Integer retries;

    @Pattern(regexp = "HEALTHY|UNHEALTHY", message = "健康状态仅支持 HEALTHY / UNHEALTHY")
    @Schema(description = "健康状态")
    private String healthStatus;

    @Min(value = 0, message = "启用状态仅支持 0 或 1")
    @Max(value = 1, message = "启用状态仅支持 0 或 1")
    @Schema(description = "启用：1 是 / 0 否")
    private Integer enabled;

    @Min(value = 5, message = "超时不能小于 5 秒")
    @Max(value = 300, message = "超时不能大于 300 秒")
    @Schema(description = "上游调用超时（秒）")
    private Integer timeoutSeconds;
}

package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 模型渠道视图，永不返回上游 Key 明文。
 */
@Data
@Schema(description = "模型渠道")
public class ModelChannelVO {

    private Long id;

    private String name;

    private String provider;

    private String baseUrl;

    private String model;

    /** Key 掩码，如 sk-l****abcd */
    private String apiKeyPreview;

    private Integer weight;

    private String healthStatus;

    private Integer enabled;

    private Integer timeoutSeconds;

    /** 每分钟请求数配置，一期仅保存与展示 */
    private Integer rpm;

    /** 最大并发配置，一期仅保存与展示 */
    private Integer concurrency;

    /** 失败重试配置，一期仅保存与展示 */
    private Integer retries;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 渠道运营指标，按 usage_record 只读聚合。
     */
    @Data
    @Schema(description = "模型渠道运营指标")
    public static class Stats implements java.io.Serializable {

        private static final long serialVersionUID = 1L;

        private Long channelId;
        private long todayCalls;
        private Integer avgLatencyMs;
        private BigDecimal successRate;
    }
}

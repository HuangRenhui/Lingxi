package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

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

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}

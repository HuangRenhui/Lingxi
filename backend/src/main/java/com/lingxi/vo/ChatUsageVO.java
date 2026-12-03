package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 一次模型调用的真实用量。
 */
@Data
@Schema(description = "模型调用用量")
public class ChatUsageVO {

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer totalTokens;

    private Integer cachedTokens;
}

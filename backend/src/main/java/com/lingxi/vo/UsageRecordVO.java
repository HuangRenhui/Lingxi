package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 用量记录视图对象。
 */
@Data
@Schema(description = "用量记录")
public class UsageRecordVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String requestId;

    private String service;

    private String operation;

    private String model;

    private Integer statusCode;

    private Integer durationMs;

    private Integer inputTokens;

    private Integer outputTokens;

    private Integer cachedTokens;

    private BigDecimal unitCount;

    private BigDecimal costAmount;

    private BigDecimal chargeCredits;

    private BigDecimal balanceAfter;

    private Long channelId;

    private String errorMessage;

    private LocalDateTime createdAt;

    @Schema(description = "调用用户 ID，仅管理端返回")
    private Long userId;

    @Schema(description = "用户名，仅管理端返回")
    private String username;

    @Schema(description = "昵称，仅管理端返回")
    private String nickname;
}

package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Top 用户报表项。
 */
@Data
@Schema(description = "Top 用户")
public class ReportTopUserVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;

    private String username;

    private String nickname;

    @Schema(description = "当前生效套餐名称，无则“—”")
    private String planName;

    private long requests;

    private BigDecimal credits;

    private BigDecimal cost;
}

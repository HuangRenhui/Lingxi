package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Top 模型报表项。
 */
@Data
@Schema(description = "Top 模型")
public class ReportTopModelVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String model;

    private long requests;

    private BigDecimal credits;

    private BigDecimal cost;

    @Schema(description = "调用次数占区间总调用次数百分比")
    private BigDecimal share;
}

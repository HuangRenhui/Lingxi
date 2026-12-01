package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 报表结构占比项。
 */
@Data
@Schema(description = "报表结构占比")
public class ReportShareVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String name;

    private long count;

    @Schema(description = "积分，套餐维度为 0")
    private BigDecimal credits;

    private BigDecimal percent;
}

package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 报表趋势点。
 */
@Data
@Schema(description = "报表趋势点")
public class ReportTrendPointVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "周期标识：day=yyyy-MM-dd / week=yyyy-Www / month=yyyy-MM")
    private String period;

    private BigDecimal revenue;

    private long orders;

    private long paidOrders;

    private long requests;

    private BigDecimal credits;

    private long newUsers;
}

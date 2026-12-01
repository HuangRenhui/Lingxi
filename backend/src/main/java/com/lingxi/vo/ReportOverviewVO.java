package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 数据报表概览。
 */
@Data
@Schema(description = "数据报表概览")
public class ReportOverviewVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "区间营收（积分）")
    private BigDecimal revenue;

    @Schema(description = "区间新建订单数")
    private long orderCount;

    @Schema(description = "区间支付成功订单数")
    private long paidOrderCount;

    @Schema(description = "客单价")
    private BigDecimal averageOrderAmount;

    @Schema(description = "区间新增用户数")
    private long newUsers;

    @Schema(description = "用户总数")
    private long totalUsers;

    @Schema(description = "区间活跃调用用户数")
    private long activeUsers;

    @Schema(description = "区间调用次数")
    private long usageRequests;

    @Schema(description = "区间成功调用扣减积分")
    private BigDecimal usageCredits;

    @Schema(description = "区间上游成本")
    private BigDecimal usageCost;

    @Schema(description = "毛利率百分比")
    private BigDecimal grossMargin;

    @Schema(description = "当前生效订阅数")
    private long activeSubscriptions;
}

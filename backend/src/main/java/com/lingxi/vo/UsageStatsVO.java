package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

/**
 * 用量统计结果。
 */
@Data
@Schema(description = "用量统计")
public class UsageStatsVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private long totalRequests;

    private long successRequests;

    @Schema(description = "成功率百分比")
    private BigDecimal successRate;

    @Schema(description = "成功调用扣减积分合计")
    private BigDecimal totalCredits;

    @Schema(description = "全部调用上游成本合计")
    private BigDecimal totalCost;

    private long avgDurationMs;

    private long inputTokens;

    private long outputTokens;

    private long cachedTokens;

    @Schema(description = "按日趋势")
    private List<TrendPoint> trend = Collections.emptyList();

    @Schema(description = "按服务类型占比")
    private List<ShareItem> share = Collections.emptyList();

    @Data
    @Schema(description = "用量趋势点")
    public static class TrendPoint implements Serializable {

        private static final long serialVersionUID = 1L;

        private String date;

        private long requests;

        private BigDecimal credits;
    }

    @Data
    @Schema(description = "服务类型占比")
    public static class ShareItem implements Serializable {

        private static final long serialVersionUID = 1L;

        private String service;

        private long count;

        private BigDecimal percent;
    }
}

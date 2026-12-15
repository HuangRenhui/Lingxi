package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

/**
 * 管理端实时监控视图。
 */
@Data
@Schema(description = "实时监控概览")
public class MonitorOverviewVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 近 5 分钟有调用记录的去重账号数 */
    private long onlineUsers;

    /** 队列中未结束的运行记录数 */
    private long queueBacklog;

    /** 运行中记录数 */
    private long running;

    /** 近 1 小时成功调用平均延迟（毫秒） */
    private long avgLatencyMs;

    /** 近 1 小时错误率百分比 */
    private BigDecimal errorRate;

    /** 近 24 小时按小时趋势 */
    private List<TrendPoint> hourlyPoints = Collections.emptyList();

    /**
     * 渠道健康度。
     */
    @Data
    @Schema(description = "渠道健康度")
    public static class Channel implements Serializable {
        private String name;
        private long requests;
        private BigDecimal successRate;
        private long latency;
        /** HEALTHY / SLOW / DEGRADED */
        private String status;
        private String note;
    }

    /**
     * 趋势点。
     */
    @Data
    @Schema(description = "监控趋势点")
    public static class TrendPoint implements Serializable {
        private String date;
        private long requests;
        private BigDecimal credits;
    }
}

package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

/**
 * 管理端支付渠道列表、统计与配置校验结果。
 */
@Data
@Schema(description = "管理端支付渠道汇总")
public class AdminPaymentVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 渠道分页 */
    private Paged<Channel> channels = new Paged<>();

    /** 平台概览统计 */
    private Stats stats = new Stats();

    /**
     * 通用分页数据。
     */
    @Data
    @Schema(description = "分页数据")
    public static class Paged<T> implements Serializable {

        private static final long serialVersionUID = 1L;

        private List<T> list = Collections.emptyList();
        private long total;
        private long page;
        private long size;
    }

    /**
     * 支付渠道视图。
     */
    @Data
    @Schema(description = "支付渠道")
    public static class Channel implements Serializable {

        private static final long serialVersionUID = 1L;

        private String id;
        private String name;
        private String code;
        private String letter;
        private String color;
        private boolean enabled;
        private String mode;
        private String merchantId;
        private BigDecimal feeRate = BigDecimal.ZERO;
        private String settleCycle;
        private String callbackUrl;
        private BigDecimal todayAmount = BigDecimal.ZERO;
        private long todayOrders;
        private BigDecimal successRate = BigDecimal.ZERO;
        private BigDecimal totalAmount = BigDecimal.ZERO;
        private String updatedAt;
    }

    /**
     * 支付渠道概览统计。
     */
    @Data
    @Schema(description = "支付渠道统计")
    public static class Stats implements Serializable {

        private static final long serialVersionUID = 1L;

        private BigDecimal todayAmount = BigDecimal.ZERO;
        private long todayOrders;
        private BigDecimal totalAmount = BigDecimal.ZERO;
        private BigDecimal successRate = BigDecimal.ZERO;
        private long total;
        private long enabled;
    }

    /**
     * 渠道配置校验结果。
     */
    @Data
    @Schema(description = "渠道配置校验结果")
    public static class TestResult implements Serializable {

        private static final long serialVersionUID = 1L;

        private boolean ok;
        private String message;
        private String checkedAt;
    }
}

package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

/**
 * 管理端订单分页列表与概览统计。
 */
@Data
@Schema(description = "管理端订单列表")
public class AdminOrderListVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 当前页数据 */
    private List<AdminOrderVO> list = Collections.emptyList();

    /** 符合条件的总条数 */
    private long total;

    /** 当前页码 */
    private long page;

    /** 每页条数 */
    private long size;

    /** 当前筛选条件下的概览统计 */
    private Stats stats = new Stats();

    /**
     * 订单概览统计。
     */
    @Data
    @Schema(description = "订单概览统计")
    public static class Stats implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 符合筛选条件的订单总数 */
        private long total;

        /** 已完成订单金额合计（积分） */
        private BigDecimal paidAmount = BigDecimal.ZERO;

        /** 待支付订单数 */
        private long pending;

        /** 已退款订单数 */
        private long refunded;
    }
}

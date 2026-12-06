package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

/**
 * 管理端退款列表与概览统计。
 */
@Data
@Schema(description = "管理端退款列表")
public class RefundAdminListVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 当前页数据 */
    private List<RefundRequestVO> list = Collections.emptyList();

    /** 符合条件的总条数 */
    private long total;

    /** 当前页码 */
    private long page;

    /** 每页条数 */
    private long size;

    /** 待审核数量 */
    private long pending;

    /** 已通过退款金额合计（积分） */
    private BigDecimal approvedAmount = BigDecimal.ZERO;

    /** 已支付订单金额合计（积分），作为退款率分母 */
    private BigDecimal paidAmount = BigDecimal.ZERO;
}

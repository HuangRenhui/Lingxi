package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 退款申请单视图对象。
 */
@Data
@Schema(description = "退款申请单")
public class RefundRequestVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 退款单 ID */
    private Long id;

    /** 退款单号 */
    private String refundNo;

    /** 关联订单号 */
    private String orderNo;

    /** 申请用户 ID */
    private Long userId;

    /** 用户名 */
    private String username;

    /** 用户昵称 */
    private String nickname;

    /** 退款金额（积分） */
    private BigDecimal amount;

    /** 订单类型快照 */
    private String type;

    /** 退款原因 */
    private String reason;

    /** 状态 */
    private String status;

    /** 申请时间 */
    private LocalDateTime appliedAt;

    /** 审核时间 */
    private LocalDateTime handledAt;

    /** 审核备注 */
    private String note;
}

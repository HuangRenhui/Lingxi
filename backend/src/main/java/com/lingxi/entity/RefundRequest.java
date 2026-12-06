package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 退款申请单实体，对应表 refund_request。
 *
 * <p>退款单记录用户申请与管理员审核结果；资金变动由审核通过后驱动，
 * 状态只能按 PENDING → APPROVED / REJECTED 流转。</p>
 */
@Data
@TableName("refund_request")
public class RefundRequest {

    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 退款单号 */
    private String refundNo;

    /** 关联订单号 */
    private String orderNo;

    /** 申请用户 ID */
    private Long userId;

    /** 退款金额（积分） */
    private BigDecimal amount;

    /** 订单类型快照 */
    private String type;

    /** 退款原因 */
    private String reason;

    /** 状态：PENDING / APPROVED / REJECTED */
    private String status;

    /** 申请时间 */
    private LocalDateTime appliedAt;

    /** 审核时间 */
    private LocalDateTime handledAt;

    /** 审核备注 */
    private String handleNote;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /** 逻辑删除标记：0 正常，1 已删除 */
    @TableLogic
    private Integer deleted;
}

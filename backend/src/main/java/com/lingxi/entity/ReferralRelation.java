package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 邀请关系实体，对应表 referral_relation。
 *
 * <p>奖励发放以 biz_no 作为钱包流水幂等键，避免重复入账。</p>
 */
@Data
@TableName("referral_relation")
public class ReferralRelation {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 邀请人用户 ID */
    private Long inviterUserId;

    /** 被邀请人用户 ID */
    private Long inviteeUserId;

    /** 邀请渠道：邀请链接 / 邀请码 */
    private String channel;

    /** 状态：PENDING / GRANTED / VOID */
    private String status;

    /** 邀请人奖励积分 */
    private BigDecimal reward;

    /** 被邀请人首充金额 */
    private BigDecimal paidAmount;

    /** 邀请人奖励是否已提现：0 否 / 1 是 */
    private Integer paidOut;

    /** 钱包流水幂等键：REFERRAL-<关系ID> */
    private String bizNo;

    /** 被邀请人注册时间 */
    private LocalDateTime registeredAt;

    /** 奖励发放时间 */
    private LocalDateTime grantedAt;

    /** 备注 */
    private String note;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}

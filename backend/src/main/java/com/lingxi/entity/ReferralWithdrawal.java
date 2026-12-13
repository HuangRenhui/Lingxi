package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 推荐奖励提现记录，对应表 referral_withdrawal。
 */
@Data
@TableName("referral_withdrawal")
public class ReferralWithdrawal {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 提现用户 ID */
    private Long userId;

    /** 提现积分 */
    private BigDecimal amount;

    /** 钱包流水幂等键：REFERRAL-WITHDRAW-<用户ID>-<批次> */
    private String bizNo;

    /** 本次提现覆盖的邀请关系 ID，逗号分隔 */
    private String relationIds;

    private LocalDateTime createdAt;

    @TableLogic
    private Integer deleted;
}

package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 推荐奖励规则实体，对应表 referral_rule（单行配置）。
 */
@Data
@TableName("referral_rule")
public class ReferralRule {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 推荐计划是否启用 */
    private Integer enabled;

    /** 邀请人奖励积分 */
    private BigDecimal inviterReward;

    /** 被邀请人奖励积分 */
    private BigDecimal inviteeReward;

    /** 发放条件：REGISTER / FIRST_PAY，一期只落库展示 */
    private String rewardCondition;

    /** 邀请链接有效天数 */
    private Integer validDays;

    /** 单人最大邀请数 */
    private Integer maxInvites;

    /** 邀请链接域名 */
    private String linkDomain;

    /** 是否启用邀请海报 */
    private Integer posterEnabled;

    /** 规则备注 */
    private String remark;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}

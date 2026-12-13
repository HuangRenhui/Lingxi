package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 用户端推荐收益视图。
 */
@Data
@Schema(description = "用户端推荐收益概览")
public class ReferralOverviewVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 被邀请人累计首充金额 */
    private BigDecimal totalAmount;

    /** 待提现邀请奖励 */
    private BigDecimal pendingReward;

    /** 已提现邀请奖励 */
    private BigDecimal paidReward;

    /** 单次邀请奖励（规则配置） */
    private BigDecimal inviteReward;

    /** 邀请总人数 */
    private long invitees;

    /** 有效邀请人数 */
    private long activeInvitees;

    /** 当前等级 */
    private String level;

    /** 下一等级 */
    private String nextLevel;

    /** 当前等级进度百分比 */
    private int progress;

    /** 距下一等级还需邀请人数 */
    private int needMore;

    /** 携带邀请码的推荐链接 */
    private String referralLink;

    /** 分页明细 */
    private Paged<Record> records;

    /**
     * 通用分页对象。
     */
    @Data
    @Schema(description = "分页结果")
    public static class Paged<T> implements Serializable {
        private List<T> list;
        private long total;
        private int page;
        private int size;
    }

    /**
     * 推荐明细。
     */
    @Data
    @Schema(description = "推荐明细")
    public static class Record implements Serializable {
        private Long id;
        private String name;
        private String username;
        private String registeredAt;
        /** 待激活 / 有效 / 已失效 */
        private String status;
        private BigDecimal spent;
        private BigDecimal reward;
    }
}

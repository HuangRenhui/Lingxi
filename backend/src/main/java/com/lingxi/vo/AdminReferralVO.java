package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

/**
 * 管理端推荐记录、统计与规则汇总。
 */
@Data
@Schema(description = "管理端推荐汇总")
public class AdminReferralVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 推荐记录分页 */
    private Paged<Record> records = new Paged<>();

    /** 平台统计 */
    private Stats stats = new Stats();

    /** 奖励规则 */
    private Rule rules = new Rule();

    @Data
    @Schema(description = "分页数据")
    public static class Paged<T> implements Serializable {

        private static final long serialVersionUID = 1L;

        private List<T> list = Collections.emptyList();
        private long total;
        private long page;
        private long size;
    }

    @Data
    @Schema(description = "推荐记录")
    public static class Record implements Serializable {

        private static final long serialVersionUID = 1L;

        private Long id;
        private String inviter;
        private String inviterUsername;
        private String invitee;
        private String inviteeUsername;
        private String channel;
        private String status;
        private BigDecimal reward = BigDecimal.ZERO;
        private String registeredAt;
        private String grantedAt;
        private String note;
    }

    @Data
    @Schema(description = "推荐统计")
    public static class Stats implements Serializable {

        private static final long serialVersionUID = 1L;

        private long total;
        private long granted;
        private long pending;
        private BigDecimal rewardPaid = BigDecimal.ZERO;
    }

    @Data
    @Schema(description = "推荐规则")
    public static class Rule implements Serializable {

        private static final long serialVersionUID = 1L;

        private boolean enabled;
        private BigDecimal inviterReward = BigDecimal.ZERO;
        private BigDecimal inviteeReward = BigDecimal.ZERO;
        private String condition;
        private int validDays;
        private int maxInvites;
        private String linkDomain;
        private boolean posterEnabled;
        private String remark;
        private String updatedAt;
    }
}

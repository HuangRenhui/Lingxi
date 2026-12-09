package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

/**
 * 管理端积分账户、流水与统计汇总。
 */
@Data
@Schema(description = "管理端积分汇总")
public class AdminCreditVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 积分账户分页 */
    private Paged<Account> accounts = new Paged<>();

    /** 积分流水分页 */
    private Paged<Transaction> transactions = new Paged<>();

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
     * 用户积分账户视图。
     */
    @Data
    @Schema(description = "积分账户")
    public static class Account implements Serializable {

        private static final long serialVersionUID = 1L;

        private Long userId;
        private String username;
        private String nickname;
        private String plan;
        private BigDecimal balance = BigDecimal.ZERO;
        private BigDecimal gained = BigDecimal.ZERO;
        private BigDecimal consumed = BigDecimal.ZERO;
        private String lastChange;
    }

    /**
     * 积分流水视图。
     */
    @Data
    @Schema(description = "积分流水")
    public static class Transaction implements Serializable {

        private static final long serialVersionUID = 1L;

        private Long id;
        private String time;
        /** 展示用用户名，兼容演示数据字段 */
        private String user;
        private String username;
        private String nickname;
        private String type;
        private BigDecimal amount = BigDecimal.ZERO;
        private BigDecimal balance = BigDecimal.ZERO;
        private String note;
        private String operator;
    }

    /**
     * 积分概览统计。
     */
    @Data
    @Schema(description = "积分概览统计")
    public static class Stats implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 全部账户余额之和 */
        private BigDecimal totalCredits = BigDecimal.ZERO;

        /** 本月发放积分 */
        private BigDecimal monthGained = BigDecimal.ZERO;

        /** 本月消耗积分（正数） */
        private BigDecimal monthConsumed = BigDecimal.ZERO;

        /** 余额大于 0 的用户数 */
        private long participants;
    }
}

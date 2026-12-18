package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 管理端定时任务视图，聚合任务定义、归属用户与最近一次运行态。
 */
@Data
@Schema(description = "管理端定时任务")
public class AdminTaskVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String name;

    private String promptTemplate;

    /** 归属用户展示名 */
    private String user;

    /** 归属用户登录名 */
    private String username;

    private String model;

    /** 人类可读的执行频率，如「每天 09:00」 */
    private String frequency;

    /** 云端 / 本机 */
    private String location;

    private String timezone;

    /** ENABLED / DISABLED */
    private String status;

    private Long runCount;

    /** 最近一次运行结果状态，如 SUCCESS / FAILED */
    private String lastStatus;

    private LocalDateTime lastRunAt;

    private Integer maxRounds;

    private LocalDateTime createdAt;

    /**
     * 管理端任务概览统计。
     */
    @Data
    @Schema(description = "管理端任务概览统计")
    public static class Stats implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 任务总数 */
        private long total;

        /** 启用中任务数 */
        private long enabled;

        /** 累计运行次数 */
        private long runs;

        /** 最近一次运行失败的任务数 */
        private long failing;
    }
}

package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 管理端任务运行队列视图。
 */
@Data
@Schema(description = "管理端任务运行队列")
public class AdminTaskRunVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 任务名称 */
    private String name;

    /** 运行用户展示名 */
    private String user;

    /** 实际轮次 / 最大轮次，如 3 / 6 */
    private String round;

    /** PENDING / RUNNING / SUCCESS / FAILED / ROUND_LIMIT / CANCELLED */
    private String status;

    private LocalDateTime startedAt;

    /** 耗时描述，如 1m 42s；未开始为 — */
    private String duration;

    /** 云端 / 本机 */
    private String location;
}

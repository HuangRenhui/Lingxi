package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 定时任务运行实例视图。
 */
@Data
@Schema(description = "任务运行实例")
public class TaskRunVO {

    private Long id;

    private Long taskId;

    private String taskName;

    private String status;

    /** CLOUD_WORKER / LOCAL_RUNNER */
    private String channel;

    /** SCHEDULE / MANUAL */
    private String triggerType;

    private Integer rounds;

    private String promptFinal;

    private String resultSummary;

    private String error;

    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;

    private LocalDateTime createdAt;
}

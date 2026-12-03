package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 定时任务运行实例，对应表 ai_task_run。
 */
@Data
@TableName("ai_task_run")
public class AiTaskRun {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 任务 ID */
    private Long taskId;

    /** 属主用户 */
    private Long userId;

    /** PENDING / RUNNING / SUCCESS / FAILED / ROUND_LIMIT / CANCELLED */
    private String status;

    /** CLOUD_WORKER / LOCAL_RUNNER */
    private String channel;

    /** 触发方式：SCHEDULE / MANUAL */
    private String triggerType;

    /** 实际消耗轮次 */
    private Integer rounds;

    /** 渲染后的提示词 */
    private String promptFinal;

    /** 结果摘要 */
    private String resultSummary;

    /** 失败原因 */
    private String error;

    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;

    private LocalDateTime createdAt;
}

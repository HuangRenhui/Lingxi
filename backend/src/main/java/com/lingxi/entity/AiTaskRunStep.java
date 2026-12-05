package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 定时任务运行步骤，保存多轮编排的调用轨迹。
 */
@Data
@TableName("ai_task_run_step")
public class AiTaskRunStep {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long runId;

    /** 轮次，0 为准备阶段 */
    private Integer roundNo;

    /** system / user / assistant / tool / error */
    private String role;

    private String content;

    private String toolType;

    private Long toolId;

    private String toolName;

    private LocalDateTime createdAt;
}

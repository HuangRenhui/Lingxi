package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 任务运行步骤视图。
 */
@Data
@Schema(description = "任务运行步骤")
public class TaskRunStepVO {

    private Long id;

    private Integer roundNo;

    /** system / user / assistant / tool / error */
    private String role;

    private String content;

    private String toolType;

    private Long toolId;

    private String toolName;

    private LocalDateTime createdAt;
}

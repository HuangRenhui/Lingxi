package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 任务工具授权视图。
 */
@Data
@Schema(description = "任务工具授权")
public class TaskToolAuthVO {

    private String type;

    private Long targetId;

    private String targetName;

    private LocalDateTime createdAt;
}

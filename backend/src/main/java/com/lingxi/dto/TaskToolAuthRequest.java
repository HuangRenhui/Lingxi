package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 任务工具授权请求。
 */
@Data
@Schema(description = "任务工具授权请求")
public class TaskToolAuthRequest {

    @NotBlank(message = "工具类型不能为空")
    @Pattern(regexp = "^(?:SKILL|MCP)$", message = "工具类型仅支持 SKILL / MCP")
    private String type;

    @Min(value = 1, message = "工具 ID 不合法")
    private Long targetId;
}

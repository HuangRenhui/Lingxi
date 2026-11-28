package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 向设备下发任务请求。
 */
@Data
@Schema(description = "设备任务下发")
public class TaskDispatchRequest {

    @NotBlank(message = "下发内容不能为空")
    @Size(max = 4096, message = "下发内容不能超过 4096 个字符")
    @Schema(description = "下发到设备的文本")
    private String message;
}

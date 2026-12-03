package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 单条对话消息。
 */
@Data
@Schema(description = "对话消息")
public class ChatMessageRequest {

    @NotBlank(message = "消息角色不能为空")
    @Pattern(regexp = "system|user|assistant|tool", message = "消息角色仅支持 system / user / assistant / tool")
    @Schema(description = "消息角色", example = "user")
    private String role;

    @NotBlank(message = "消息内容不能为空")
    @Size(max = 12000, message = "消息内容不能超过 12000 个字符")
    @Schema(description = "消息内容")
    private String content;
}

package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 应用与工具开关更新请求。
 */
@Data
@Schema(description = "应用开关更新请求")
public class ApplicationSwitchSaveRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 应用/工具 key */
    @NotBlank(message = "应用标识不能为空")
    @Size(max = 64, message = "应用标识不能超过 64 字")
    private String appKey;

    /** 是否启用 */
    @NotNull(message = "启用状态不能为空")
    private Boolean enabled;
}

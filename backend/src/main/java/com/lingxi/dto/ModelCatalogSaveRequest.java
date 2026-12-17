package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 模型目录保存请求。
 */
@Data
@Schema(description = "模型目录保存请求")
public class ModelCatalogSaveRequest {

    @NotBlank(message = "模型标识不能为空")
    @Pattern(regexp = "^[a-z0-9-._]+$", message = "标识只能包含小写字母、数字与 - . _")
    @Size(max = 64)
    @Schema(description = "模型标识（slug）")
    private String modelKey;

    @NotBlank(message = "展示名称不能为空")
    @Size(max = 64)
    private String name;

    @NotBlank(message = "应用图标不能为空")
    @Size(max = 48)
    private String appKey;

    @Size(max = 48)
    private String vendor;

    @Size(max = 64)
    private String provider;

    @NotBlank(message = "类型不能为空")
    @Pattern(regexp = "^(chat|image|video|music)$", message = "类型仅支持 chat/image/video/music")
    private String category;

    private List<String> capabilities;

    @Size(max = 24)
    private String unit;

    @NotNull(message = "单价不能为空")
    @DecimalMin(value = "0", message = "单价不能为负")
    private BigDecimal price;

    @NotNull(message = "倍率不能为空")
    @DecimalMin(value = "0.1", message = "倍率不能小于 0.1")
    private BigDecimal multiplier;

    @Size(max = 24)
    private String context;

    private BigDecimal defaultTemp;

    private Integer maxOutput;

    private Integer sort;

    @Size(max = 255)
    private String description;

    private Boolean recommended;

    private Boolean enabled;
}

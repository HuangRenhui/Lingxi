package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 用户端可选模型。
 */
@Data
@Schema(description = "可选模型")
public class ModelOptionVO {

    /** 模型标识，直接作为 /chat 的 model 参数 */
    private String name;

    /** 提供该模型的渠道名称 */
    private String provider;
}

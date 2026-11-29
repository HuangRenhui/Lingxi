package com.lingxi.dto;

import lombok.Data;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 更新敏感词请求。
 */
@Data
public class SensitiveWordUpdateRequest {

    @NotNull(message = "请提供启用状态")
    private Boolean enabled;

    /** 可选，修改词文本；为空不改。 */
    @Size(max = 64, message = "敏感词不能超过 64 个字符")
    private String word;

    /** 可选，修改分类；非法值归入「其他」。 */
    @Size(max = 32, message = "分类不能超过 32 个字符")
    private String category;

    /** 可选，修改等级；非法值归入「中」。 */
    @Size(max = 8, message = "等级不能超过 8 个字符")
    private String level;
}

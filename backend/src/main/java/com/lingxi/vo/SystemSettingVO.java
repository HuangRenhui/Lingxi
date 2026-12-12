package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 管理端系统设置视图。
 */
@Data
@Schema(description = "系统设置")
public class SystemSettingVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String siteName;
    private String supportEmail;
    private String announcement;
    private boolean allowRegister;
    private int defaultCredits;
    private int maxRounds;
    private String defaultTimezone;
    private int maxConcurrent;
    private boolean maintenance;
    private String updatedAt;
}

package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 用量记录列表与统计的共用筛选条件。
 */
@Data
@Schema(description = "用量记录筛选条件")
public class UsageQuery {

    @Schema(description = "服务类型：CHAT / IMAGE / VIDEO / MUSIC", example = "CHAT")
    private String service;

    @Schema(description = "接口操作，精确匹配", example = "chat/completions")
    private String operation;

    @Schema(description = "模型标识，精确匹配", example = "gpt-4o")
    private String model;

    @Schema(description = "上游状态码", example = "200")
    private Integer statusCode;

    @Schema(description = "开始日期（含）", example = "2026-11-01")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;

    @Schema(description = "结束日期（含）", example = "2026-11-27")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;

    @Schema(description = "关键字，匹配接口操作与模型；管理端同时匹配用户名与昵称")
    private String keyword;
}

package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 数据报表查询条件。
 */
@Data
@Schema(description = "报表查询条件")
public class ReportQuery {

    @Schema(description = "开始日期（含），缺省为结束日期前 29 天", example = "2026-10-29")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;

    @Schema(description = "结束日期（含），缺省为今天", example = "2026-11-27")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;

    @Schema(description = "趋势粒度：day / week / month，默认 day", example = "day")
    private String granularity;

    @Schema(description = "Top 条数，默认 10，最大 50", example = "10")
    private Integer limit;

    @Schema(description = "分布维度：service / plan", example = "service")
    private String dimension;
}

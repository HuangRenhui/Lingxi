package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.service.ReportService;
import com.lingxi.vo.ReportOverviewVO;
import com.lingxi.vo.ReportShareVO;
import com.lingxi.vo.ReportTopModelVO;
import com.lingxi.vo.ReportTopUserVO;
import com.lingxi.vo.ReportTrendPointVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 管理端数据报表接口。
 */
@RestController
@RequestMapping("/admin/reports")
@RequiredArgsConstructor
@Tag(name = "31. 数据报表")
public class AdminReportController {

    private final ReportService reportService;

    @GetMapping("/overview")
    @Operation(summary = "报表概览")
    public Result<ReportOverviewVO> overview(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return Result.success(reportService.overview(startDate, endDate));
    }

    @GetMapping("/trend")
    @Operation(summary = "营收与用量趋势")
    public Result<List<ReportTrendPointVO>> trend(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String granularity) {
        return Result.success(reportService.trend(startDate, endDate, granularity));
    }

    @GetMapping("/top-models")
    @Operation(summary = "Top 模型")
    public Result<List<ReportTopModelVO>> topModels(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Integer limit) {
        return Result.success(reportService.topModels(startDate, endDate, limit));
    }

    @GetMapping("/top-users")
    @Operation(summary = "Top 用户")
    public Result<List<ReportTopUserVO>> topUsers(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Integer limit) {
        return Result.success(reportService.topUsers(startDate, endDate, limit));
    }

    @GetMapping("/distribution")
    @Operation(summary = "服务与套餐分布")
    public Result<List<ReportShareVO>> distribution(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String dimension) {
        return Result.success(reportService.distribution(startDate, endDate, dimension));
    }
}

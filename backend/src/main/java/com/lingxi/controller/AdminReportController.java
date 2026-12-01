package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.ReportQuery;
import com.lingxi.service.ReportService;
import com.lingxi.vo.ReportOverviewVO;
import com.lingxi.vo.ReportShareVO;
import com.lingxi.vo.ReportTopModelVO;
import com.lingxi.vo.ReportTopUserVO;
import com.lingxi.vo.ReportTrendPointVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
    public Result<ReportOverviewVO> overview(ReportQuery query) {
        return Result.success(reportService.overview(query));
    }

    @GetMapping("/trend")
    @Operation(summary = "营收与用量趋势")
    public Result<List<ReportTrendPointVO>> trend(ReportQuery query) {
        return Result.success(reportService.trend(query));
    }

    @GetMapping("/top-models")
    @Operation(summary = "Top 模型")
    public Result<List<ReportTopModelVO>> topModels(ReportQuery query) {
        return Result.success(reportService.topModels(query));
    }

    @GetMapping("/top-users")
    @Operation(summary = "Top 用户")
    public Result<List<ReportTopUserVO>> topUsers(ReportQuery query) {
        return Result.success(reportService.topUsers(query));
    }

    @GetMapping("/distribution")
    @Operation(summary = "服务与套餐分布")
    public Result<List<ReportShareVO>> distribution(ReportQuery query) {
        return Result.success(reportService.distribution(query));
    }
}

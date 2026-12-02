package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.UsageRecordCreateRequest;
import com.lingxi.service.UsageService;
import com.lingxi.vo.PageResult;
import com.lingxi.vo.UsageRecordVO;
import com.lingxi.vo.UsageStatsVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import java.time.LocalDate;

/**
 * 管理端用量记录接口。
 */
@RestController
@RequestMapping("/admin/usages")
@RequiredArgsConstructor
@Tag(name = "30. 管理端用量记录")
public class AdminUsageController {

    private final UsageService usageService;

    @GetMapping
    @Operation(summary = "用量记录列表")
    public Result<PageResult<UsageRecordVO>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String service,
            @RequestParam(required = false) String operation,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Integer statusCode,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String keyword) {
        return Result.success(usageService.listAll(page, size, service, operation, model,
                statusCode, startDate, endDate, keyword));
    }

    @GetMapping("/stats")
    @Operation(summary = "平台用量统计")
    public Result<UsageStatsVO> stats(
            @RequestParam(required = false) String service,
            @RequestParam(required = false) String operation,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Integer statusCode,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String keyword) {
        return Result.success(usageService.statsAll(service, operation, model,
                statusCode, startDate, endDate, keyword));
    }

    @GetMapping("/{id}")
    @Operation(summary = "用量记录详情")
    public Result<UsageRecordVO> get(@PathVariable Long id) {
        return Result.success(usageService.get(id));
    }

    @PostMapping
    @Operation(summary = "补录用量记录")
    public Result<UsageRecordVO> create(@Valid @RequestBody UsageRecordCreateRequest request) {
        return Result.success(usageService.create(request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除用量记录")
    public Result<Void> delete(@PathVariable Long id) {
        usageService.delete(id);
        return Result.success();
    }
}

package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.service.OperationLogService;
import com.lingxi.vo.OperationLogVO;
import com.lingxi.vo.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端操作日志接口。
 */
@RestController
@RequestMapping("/admin/operation-logs")
@RequiredArgsConstructor
@Tag(name = "42. 管理端操作日志")
public class AdminOperationLogController {

    private final OperationLogService operationLogService;

    @GetMapping
    @Operation(summary = "操作日志分页列表")
    public Result<PageResult<OperationLogVO>> list(@RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "20") int size,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String module,
                                                   @RequestParam(required = false) String result,
                                                   @RequestParam(required = false) String startDate,
                                                   @RequestParam(required = false) String endDate) {
        return Result.success(operationLogService.list(page, size, keyword, module, result, startDate, endDate));
    }

    @GetMapping("/stats")
    @Operation(summary = "操作日志汇总统计")
    public Result<OperationLogVO.Stats> stats() {
        return Result.success(operationLogService.stats());
    }
}

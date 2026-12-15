package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.service.TaskRunService;
import com.lingxi.vo.AdminTaskRunVO;
import com.lingxi.vo.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端任务运行队列接口。
 */
@RestController
@RequestMapping("/admin/task-runs")
@RequiredArgsConstructor
@Tag(name = "40. 管理端任务运行队列")
public class AdminTaskRunController {

    private final TaskRunService taskRunService;

    @GetMapping
    @Operation(summary = "任务运行队列分页列表")
    public Result<PageResult<AdminTaskRunVO>> list(@RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size,
                                                    @RequestParam(required = false) String status) {
        return Result.success(taskRunService.listQueue(page, size, status));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "终止任务运行")
    public Result<Void> cancel(@PathVariable Long id) {
        taskRunService.cancelByAdmin(id);
        return Result.success();
    }
}

package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.TaskStatusRequest;
import com.lingxi.service.AgentTaskService;
import com.lingxi.vo.AdminTaskVO;
import com.lingxi.vo.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * 管理端定时任务接口：跨用户查看与启停。
 */
@RestController
@RequestMapping("/admin/tasks")
@RequiredArgsConstructor
@Tag(name = "41. 管理端任务管理")
public class AdminTaskController {

    private final AgentTaskService agentTaskService;

    @GetMapping
    @Operation(summary = "任务列表（支持分页与筛选）")
    public Result<PageResult<AdminTaskVO>> list(@RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "10") int size,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) String location,
                                                @RequestParam(required = false) String model) {
        return Result.success(agentTaskService.listAdmin(page, size, keyword, status, location, model));
    }

    @GetMapping("/stats")
    @Operation(summary = "任务概览统计")
    public Result<AdminTaskVO.Stats> stats() {
        return Result.success(agentTaskService.adminTaskStats());
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "管理员启用 / 停用任务")
    public Result<AdminTaskVO> updateStatus(@PathVariable Long id,
                                            @Valid @RequestBody TaskStatusRequest request) {
        return Result.success(agentTaskService.updateStatusByAdmin(id, request.getStatus()));
    }
}

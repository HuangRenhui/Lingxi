package com.lingxi.controller;

import com.lingxi.service.MonitorService;
import com.lingxi.common.Result;
import com.lingxi.vo.MonitorOverviewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端实时监控接口。
 */
@RestController
@RequestMapping("/admin/monitor")
@RequiredArgsConstructor
@Tag(name = "39. 管理端实时监控")
public class AdminMonitorController {

    private final MonitorService monitorService;

    @GetMapping("/overview")
    @Operation(summary = "监控概览：在线用户、队列、延迟、错误率与 24 小时趋势")
    public Result<MonitorOverviewVO> overview() {
        return Result.success(monitorService.overview());
    }

    @GetMapping("/channels")
    @Operation(summary = "渠道健康度")
    public Result<List<MonitorOverviewVO.Channel>> channels() {
        return Result.success(monitorService.channels());
    }
}

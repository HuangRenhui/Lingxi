package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.service.SubscriptionPlanLogService;
import com.lingxi.vo.PageResult;
import com.lingxi.vo.SubscriptionPlanLogVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端订阅套餐变更记录接口。
 */
@RestController
@RequestMapping("/admin/subscription-plan-logs")
@RequiredArgsConstructor
@Tag(name = "43. 管理端套餐变更记录")
public class AdminSubscriptionPlanLogController {

    private final SubscriptionPlanLogService subscriptionPlanLogService;

    @GetMapping
    @Operation(summary = "套餐变更记录分页列表")
    public Result<PageResult<SubscriptionPlanLogVO>> list(@RequestParam(defaultValue = "1") int page,
                                                          @RequestParam(defaultValue = "20") int size) {
        return Result.success(subscriptionPlanLogService.list(page, size));
    }
}

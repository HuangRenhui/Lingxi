package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.service.AdminOrderService;
import com.lingxi.vo.AdminOrderListVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端订单接口。
 */
@RestController
@RequestMapping("/admin/orders")
@RequiredArgsConstructor
@Tag(name = "33. 管理端订单")
public class AdminOrderController {

    private final AdminOrderService adminOrderService;

    /**
     * 分页查询全平台订单及概览统计。
     */
    @GetMapping
    @Operation(summary = "订单列表")
    public Result<AdminOrderListVO> list(@RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String type,
                                         @RequestParam(required = false) String payMethod,
                                         @RequestParam(required = false) String keyword) {
        return Result.success(adminOrderService.list(page, size, status, type, payMethod, keyword));
    }
}

package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.RefundReviewRequest;
import com.lingxi.service.AdminRefundService;
import com.lingxi.vo.RefundAdminListVO;
import com.lingxi.vo.RefundRequestVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * 管理端退款审核接口。
 */
@RestController
@RequestMapping("/admin/refunds")
@RequiredArgsConstructor
@Tag(name = "32. 管理端退款审核")
public class AdminRefundController {

    private final AdminRefundService adminRefundService;

    /**
     * 分页查询退款申请及概览统计。
     */
    @GetMapping
    @Operation(summary = "退款申请列表")
    public Result<RefundAdminListVO> list(@RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "20") int size,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(required = false) String keyword) {
        return Result.success(adminRefundService.list(page, size, status, keyword));
    }

    /**
     * 查询退款申请详情。
     */
    @GetMapping("/{id}")
    @Operation(summary = "退款申请详情")
    public Result<RefundRequestVO> get(@PathVariable Long id) {
        return Result.success(adminRefundService.get(id));
    }

    /**
     * 审核退款申请，状态为 APPROVED 或 REJECTED。
     */
    @PostMapping("/{id}/review")
    @Operation(summary = "审核退款申请")
    public Result<RefundRequestVO> review(@PathVariable Long id,
                                          @Valid @RequestBody RefundReviewRequest request) {
        return Result.success(adminRefundService.review(id, request));
    }
}

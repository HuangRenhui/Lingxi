package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.AdminPaymentChannelRequest;
import com.lingxi.service.AdminPaymentService;
import com.lingxi.vo.AdminPaymentVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端支付渠道接口。
 */
@RestController
@RequestMapping("/admin/payments")
@RequiredArgsConstructor
@Tag(name = "35. 管理端支付渠道")
public class AdminPaymentController {

    private final AdminPaymentService adminPaymentService;

    /**
     * 分页查询渠道列表与交易统计。
     */
    @GetMapping
    @Operation(summary = "支付渠道列表与统计")
    public Result<AdminPaymentVO> summary(@RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "20") int size,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(required = false) String mode) {
        return Result.success(adminPaymentService.summary(page, size, keyword, status, mode));
    }

    /**
     * 接入新渠道。
     */
    @PostMapping
    @Operation(summary = "接入支付渠道")
    public Result<AdminPaymentVO.Channel> create(@Valid @RequestBody AdminPaymentChannelRequest request) {
        return Result.success(adminPaymentService.create(request));
    }

    /**
     * 更新渠道配置。
     */
    @PutMapping("/{id}")
    @Operation(summary = "更新支付渠道配置")
    public Result<AdminPaymentVO.Channel> update(@PathVariable Long id,
                                                 @Valid @RequestBody AdminPaymentChannelRequest request) {
        return Result.success(adminPaymentService.update(id, request));
    }

    /**
     * 校验渠道配置完整性。
     */
    @PostMapping("/{id}/test")
    @Operation(summary = "校验支付渠道配置")
    public Result<AdminPaymentVO.TestResult> test(@PathVariable Long id) {
        return Result.success(adminPaymentService.test(id));
    }
}

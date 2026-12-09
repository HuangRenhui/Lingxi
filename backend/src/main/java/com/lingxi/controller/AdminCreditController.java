package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.AdminCreditAdjustRequest;
import com.lingxi.service.AdminCreditService;
import com.lingxi.vo.AdminCreditVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端积分接口。
 */
@RestController
@RequestMapping("/admin/credits")
@RequiredArgsConstructor
@Tag(name = "34. 管理端积分")
public class AdminCreditController {

    private final AdminCreditService adminCreditService;

    /**
     * 分页查询积分账户、流水与概览统计。
     */
    @GetMapping
    @Operation(summary = "积分账户与流水汇总")
    public Result<AdminCreditVO> summary(@RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String type) {
        return Result.success(adminCreditService.summary(page, size, keyword, type));
    }

    /**
     * 管理员增减用户积分。
     */
    @PostMapping("/adjust")
    @Operation(summary = "管理员调整积分")
    public Result<AdminCreditVO.Transaction> adjust(@Valid @RequestBody AdminCreditAdjustRequest request) {
        return Result.success(adminCreditService.adjust(request));
    }
}

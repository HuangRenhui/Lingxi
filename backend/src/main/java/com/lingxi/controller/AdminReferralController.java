package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.AdminReferralRuleSaveRequest;
import com.lingxi.service.AdminReferralService;
import com.lingxi.vo.AdminReferralVO;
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
 * 管理端推荐管理接口。
 */
@RestController
@RequestMapping("/admin/referrals")
@RequiredArgsConstructor
@Tag(name = "37. 管理端推荐管理")
public class AdminReferralController {

    private final AdminReferralService adminReferralService;

    @GetMapping
    @Operation(summary = "推荐记录、统计与规则")
    public Result<AdminReferralVO> summary(@RequestParam(defaultValue = "1") int page,
                                           @RequestParam(defaultValue = "20") int size,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String keyword) {
        return Result.success(adminReferralService.summary(page, size, status, keyword));
    }

    @PostMapping("/{id}/grant")
    @Operation(summary = "手动发放推荐奖励")
    public Result<AdminReferralVO.Record> grant(@PathVariable Long id) {
        return Result.success(adminReferralService.grant(id));
    }

    @PostMapping("/{id}/void")
    @Operation(summary = "作废待发放的推荐奖励")
    public Result<AdminReferralVO.Record> voidRecord(@PathVariable Long id) {
        return Result.success(adminReferralService.voidRecord(id));
    }

    @PutMapping("/rules")
    @Operation(summary = "保存推荐规则")
    public Result<AdminReferralVO.Rule> saveRules(@Valid @RequestBody AdminReferralRuleSaveRequest request) {
        return Result.success(adminReferralService.saveRules(request));
    }
}

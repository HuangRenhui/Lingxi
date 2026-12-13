package com.lingxi.controller;

import com.lingxi.dto.ReferralWithdrawRequest;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.ReferralService;
import com.lingxi.common.Result;
import com.lingxi.vo.ReferralOverviewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/**
 * 用户端推荐收益（B10）。
 */
@RestController
@RequestMapping("/referrals")
@RequiredArgsConstructor
@Tag(name = "38. 用户端推荐收益")
public class ReferralController {

    private final ReferralService referralService;

    @GetMapping
    @Operation(summary = "推荐收益概览（含第一页明细）")
    public Result<ReferralOverviewVO> overview(@RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "10") int size) {
        return Result.success(referralService.overview(SecurityUtils.getUserId(), page, size));
    }

    @GetMapping("/records")
    @Operation(summary = "推荐明细分页")
    public Result<ReferralOverviewVO.Paged<ReferralOverviewVO.Record>> records(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.success(referralService.records(SecurityUtils.getUserId(), page, size));
    }

    @PostMapping("/withdraw")
    @Operation(summary = "提现待提现奖励到钱包")
    public Result<BigDecimal> withdraw(@RequestBody(required = false) ReferralWithdrawRequest request) {
        BigDecimal amount = request == null ? null : request.getAmount();
        return Result.success(referralService.withdraw(SecurityUtils.getUserId(), amount));
    }
}

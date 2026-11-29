package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.RedeemCodeUseRequest;
import com.lingxi.service.RedeemCodeUseService;
import com.lingxi.vo.WalletAccountVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/redeem-codes")
@RequiredArgsConstructor
@Tag(name = "25. 用户兑换码")
public class RedeemCodeUseController {

    private final RedeemCodeUseService redeemCodeUseService;

    @PostMapping("/use")
    @Operation(summary = "使用兑换码")
    public Result<WalletAccountVO> use(@Valid @RequestBody RedeemCodeUseRequest request) {
        return Result.success(redeemCodeUseService.use(request));
    }
}

package com.lingxi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 推荐奖励提现请求。不传金额时提现全部待提现奖励。
 */
@Data
@Schema(description = "推荐奖励提现请求")
public class ReferralWithdrawRequest {

    @Schema(description = "提现积分，未传或为 0 表示全部提现", example = "20.00")
    private BigDecimal amount;
}

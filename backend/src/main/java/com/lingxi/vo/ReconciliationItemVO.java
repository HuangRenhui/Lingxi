package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 对账汇总项。
 */
@Data
@Schema(description = "对账汇总项")
public class ReconciliationItemVO {

    /** MODEL / USER / DAY / TOTAL */
    private String key;

    private String keyName;

    private long usageCount;

    private long promptTokens;

    private long completionTokens;

    private long cachedTokens;

    /** 上游成本（积分口径） */
    private BigDecimal costAmount;

    /** 用量记录中的用户扣费 */
    private BigDecimal chargeCredits;

    /** 钱包流水中已入账的模型消费 */
    private BigDecimal walletConsume;

    /** chargeCredits - walletConsume */
    private BigDecimal difference;
}

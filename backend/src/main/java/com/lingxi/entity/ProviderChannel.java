package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付渠道实体，对应表 provider_channel。
 *
 * <p>仅保存渠道配置与展示信息，交易统计由 biz_order 按 pay_method 聚合得出。</p>
 */
@Data
@TableName("provider_channel")
public class ProviderChannel {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 渠道标识，全局唯一，与 biz_order.pay_method 对应 */
    private String code;

    /** 渠道名称 */
    private String name;

    /** 列表徽标文字，为空时取名称首字 */
    private String letter;

    /** 列表徽标颜色 */
    private String color;

    /** 启用：1 是 / 0 否 */
    private Integer enabled;

    /** 支付环境：PROD / SANDBOX */
    private String mode;

    /** 商户号 */
    private String merchantId;

    /** 费率（%） */
    private BigDecimal feeRate;

    /** 结算周期：即时到账 / T+1 / T+3 / T+7 */
    private String settleCycle;

    /** 支付回调地址 */
    private String callbackUrl;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}

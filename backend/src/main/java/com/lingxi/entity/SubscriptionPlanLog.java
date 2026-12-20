package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 订阅套餐变更记录实体，对应表 subscription_plan_log。
 *
 * <p>套餐每次经管理端更新时追加一条流水，只追加不修改。</p>
 */
@Data
@TableName("subscription_plan_log")
public class SubscriptionPlanLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 套餐 ID */
    private Long planId;

    /** 套餐名称快照 */
    private String planName;

    /** 变更内容：before → after */
    private String action;

    /** 操作人用户名 */
    private String operator;

    private LocalDateTime createdAt;
}

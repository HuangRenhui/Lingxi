package com.lingxi.vo;

import com.lingxi.entity.SubscriptionPlanLog;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.format.DateTimeFormatter;

/**
 * 订阅套餐变更记录视图。
 */
@Data
@Schema(description = "订阅套餐变更记录")
public class SubscriptionPlanLogVO {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private String createdAt;
    private String planName;
    private String action;
    private String operator;

    public static SubscriptionPlanLogVO from(SubscriptionPlanLog row) {
        SubscriptionPlanLogVO vo = new SubscriptionPlanLogVO();
        vo.setCreatedAt(row.getCreatedAt() == null ? "" : row.getCreatedAt().format(TIME_FORMATTER));
        vo.setPlanName(row.getPlanName());
        vo.setAction(row.getAction());
        vo.setOperator(row.getOperator());
        return vo;
    }
}

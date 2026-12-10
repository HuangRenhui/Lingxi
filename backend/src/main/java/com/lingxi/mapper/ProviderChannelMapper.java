package com.lingxi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingxi.entity.ProviderChannel;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 支付渠道 Mapper。
 */
@Mapper
public interface ProviderChannelMapper extends BaseMapper<ProviderChannel> {

    /**
     * 按支付方式聚合订单统计，供管理端支付渠道页展示。
     *
     * <p>只统计未逻辑删除的订单；成功率以已完成订单（PAID/CANCELLED/REFUNDED）为分母。</p>
     */
    @Select("SELECT pay_method AS payMethod, "
            + "COALESCE(SUM(CASE WHEN status = 'PAID' THEN amount ELSE 0 END), 0) AS totalAmount, "
            + "COALESCE(SUM(CASE WHEN status = 'PAID' AND paid_at >= #{dayStart} THEN amount ELSE 0 END), 0) AS todayAmount, "
            + "COALESCE(SUM(CASE WHEN status = 'PAID' AND paid_at >= #{dayStart} THEN 1 ELSE 0 END), 0) AS todayOrders, "
            + "COALESCE(SUM(CASE WHEN status IN ('PAID', 'CANCELLED', 'REFUNDED') THEN 1 ELSE 0 END), 0) AS finishedOrders, "
            + "COALESCE(SUM(CASE WHEN status = 'PAID' THEN 1 ELSE 0 END), 0) AS paidOrders "
            + "FROM biz_order "
            + "WHERE deleted = 0 AND pay_method IS NOT NULL AND pay_method <> '' "
            + "GROUP BY pay_method")
    List<Map<String, Object>> selectPaymentStats(@Param("dayStart") LocalDateTime dayStart);
}

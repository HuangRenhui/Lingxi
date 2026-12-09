package com.lingxi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.lingxi.entity.BizOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Map;

/**
 * 订单 Mapper，基础数据操作由 MyBatis-Plus 提供。
 */
@Mapper
public interface BizOrderMapper extends BaseMapper<BizOrder> {

    /**
     * 按筛选条件一次聚合订单概览，避免把全量订单读入应用内存后再统计。
     *
     * <p>调用方传入的 wrapper 需显式包含逻辑删除条件；统计 wrapper 不带排序。</p>
     */
    @Select("SELECT COUNT(*) AS total, "
            + "COALESCE(SUM(CASE WHEN status = 'PAID' THEN amount ELSE 0 END), 0) AS paidAmount, "
            + "COALESCE(SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending, "
            + "COALESCE(SUM(CASE WHEN status = 'REFUNDED' THEN 1 ELSE 0 END), 0) AS refunded "
            + "FROM biz_order ${ew.customSqlSegment}")
    Map<String, Object> selectStats(@Param(Constants.WRAPPER) Wrapper<BizOrder> wrapper);
}

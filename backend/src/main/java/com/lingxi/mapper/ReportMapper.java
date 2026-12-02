package com.lingxi.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 管理端数据报表 Mapper。
 *
 * <p>报表需要跨订单、用户、订阅与用量表聚合，统一在这里维护只读 SQL；
 * 自定义 SQL 不会被 MyBatis-Plus 自动追加逻辑删除条件，因此显式写 `deleted = 0`。</p>
 */
@Mapper
public interface ReportMapper {

    /**
     * 订单概览：区间营收、支付成功订单数与新建订单数。
     */
    @Select("SELECT "
            + "COALESCE(SUM(CASE WHEN status IN ('PAID', 'REFUNDING') "
            + "AND paid_at >= #{start} AND paid_at < #{endExclusive} THEN amount ELSE 0 END), 0) AS revenue, "
            + "COALESCE(SUM(CASE WHEN status IN ('PAID', 'REFUNDING') "
            + "AND paid_at >= #{start} AND paid_at < #{endExclusive} THEN 1 ELSE 0 END), 0) AS paid_orders, "
            + "COALESCE(SUM(CASE WHEN created_at >= #{start} AND created_at < #{endExclusive} "
            + "THEN 1 ELSE 0 END), 0) AS order_count "
            + "FROM biz_order WHERE deleted = 0")
    Map<String, Object> selectOrderOverview(@Param("start") LocalDateTime start,
                                            @Param("endExclusive") LocalDateTime endExclusive);

    /**
     * 用户与订阅概览：区间新增用户、用户总数、当前生效订阅数。
     */
    @Select("SELECT "
            + "(SELECT COUNT(*) FROM sys_user WHERE deleted = 0 "
            + "AND created_at >= #{start} AND created_at < #{endExclusive}) AS new_users, "
            + "(SELECT COUNT(*) FROM sys_user WHERE deleted = 0) AS total_users, "
            + "(SELECT COUNT(*) FROM user_subscription WHERE deleted = 0 AND active_flag = 1) AS active_subscriptions")
    Map<String, Object> selectUserOverview(@Param("start") LocalDateTime start,
                                           @Param("endExclusive") LocalDateTime endExclusive);

    /**
     * 用量概览：区间调用次数、活跃用户、成功积分与上游成本。
     */
    @Select("SELECT COUNT(*) AS requests, "
            + "COUNT(DISTINCT user_id) AS active_users, "
            + "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits, "
            + "COALESCE(SUM(cost_amount), 0) AS cost "
            + "FROM usage_record WHERE deleted = 0 "
            + "AND created_at >= #{start} AND created_at < #{endExclusive}")
    Map<String, Object> selectUsageOverview(@Param("start") LocalDateTime start,
                                            @Param("endExclusive") LocalDateTime endExclusive);

    /**
     * 新建订单趋势。
     */
    @Select("SELECT DATE_FORMAT(created_at, #{periodFormat}) AS period, COUNT(*) AS orders "
            + "FROM biz_order WHERE deleted = 0 "
            + "AND created_at >= #{start} AND created_at < #{endExclusive} "
            + "GROUP BY period ORDER BY period")
    List<Map<String, Object>> selectCreatedOrderTrend(@Param("start") LocalDateTime start,
                                                      @Param("endExclusive") LocalDateTime endExclusive,
                                                      @Param("periodFormat") String periodFormat);

    /**
     * 支付成功订单趋势。
     */
    @Select("SELECT DATE_FORMAT(paid_at, #{periodFormat}) AS period, "
            + "COALESCE(SUM(amount), 0) AS revenue, COUNT(*) AS paid_orders "
            + "FROM biz_order WHERE deleted = 0 AND status IN ('PAID', 'REFUNDING') "
            + "AND paid_at >= #{start} AND paid_at < #{endExclusive} "
            + "GROUP BY period ORDER BY period")
    List<Map<String, Object>> selectPaidOrderTrend(@Param("start") LocalDateTime start,
                                                   @Param("endExclusive") LocalDateTime endExclusive,
                                                   @Param("periodFormat") String periodFormat);

    /**
     * 用量趋势。
     */
    @Select("SELECT DATE_FORMAT(created_at, #{periodFormat}) AS period, "
            + "COUNT(*) AS requests, "
            + "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits "
            + "FROM usage_record WHERE deleted = 0 "
            + "AND created_at >= #{start} AND created_at < #{endExclusive} "
            + "GROUP BY period ORDER BY period")
    List<Map<String, Object>> selectUsageTrend(@Param("start") LocalDateTime start,
                                               @Param("endExclusive") LocalDateTime endExclusive,
                                               @Param("periodFormat") String periodFormat);

    /**
     * 新增用户趋势。
     */
    @Select("SELECT DATE_FORMAT(created_at, #{periodFormat}) AS period, COUNT(*) AS new_users "
            + "FROM sys_user WHERE deleted = 0 "
            + "AND created_at >= #{start} AND created_at < #{endExclusive} "
            + "GROUP BY period ORDER BY period")
    List<Map<String, Object>> selectNewUserTrend(@Param("start") LocalDateTime start,
                                                 @Param("endExclusive") LocalDateTime endExclusive,
                                                 @Param("periodFormat") String periodFormat);

    /**
     * Top 模型：按调用次数降序。
     */
    @Select("SELECT model AS model, COUNT(*) AS requests, "
            + "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits, "
            + "COALESCE(SUM(cost_amount), 0) AS cost "
            + "FROM usage_record WHERE deleted = 0 "
            + "AND created_at >= #{start} AND created_at < #{endExclusive} "
            + "GROUP BY model ORDER BY requests DESC LIMIT #{limit}")
    List<Map<String, Object>> selectTopModels(@Param("start") LocalDateTime start,
                                              @Param("endExclusive") LocalDateTime endExclusive,
                                              @Param("limit") Integer limit);

    /**
     * Top 用户：按成功调用扣减积分降序。
     */
    @Select("SELECT user_id, COUNT(*) AS requests, "
            + "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits, "
            + "COALESCE(SUM(cost_amount), 0) AS cost "
            + "FROM usage_record WHERE deleted = 0 "
            + "AND created_at >= #{start} AND created_at < #{endExclusive} "
            + "GROUP BY user_id ORDER BY credits DESC LIMIT #{limit}")
    List<Map<String, Object>> selectTopUsers(@Param("start") LocalDateTime start,
                                             @Param("endExclusive") LocalDateTime endExclusive,
                                             @Param("limit") Integer limit);

    /**
     * 按用量服务类型分布。
     */
    @Select("SELECT service AS name, COUNT(*) AS record_count, "
            + "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits "
            + "FROM usage_record WHERE deleted = 0 "
            + "AND created_at >= #{start} AND created_at < #{endExclusive} "
            + "GROUP BY service ORDER BY record_count DESC")
    List<Map<String, Object>> selectServiceDistribution(@Param("start") LocalDateTime start,
                                                        @Param("endExclusive") LocalDateTime endExclusive);

    /**
     * 按当前生效订阅套餐分布。
     */
    @Select("SELECT plan_name AS name, COUNT(*) AS record_count "
            + "FROM user_subscription WHERE deleted = 0 AND active_flag = 1 "
            + "GROUP BY plan_name ORDER BY record_count DESC")
    List<Map<String, Object>> selectPlanDistribution();

    /**
     * 区间用量记录总数，用于计算 Top 模型占比。
     */
    @Select("SELECT COUNT(*) AS total_requests FROM usage_record WHERE deleted = 0 "
            + "AND created_at >= #{start} AND created_at < #{endExclusive}")
    Map<String, Object> selectUsageCount(@Param("start") LocalDateTime start,
                                         @Param("endExclusive") LocalDateTime endExclusive);
}

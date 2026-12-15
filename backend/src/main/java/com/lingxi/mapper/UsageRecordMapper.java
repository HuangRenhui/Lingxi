package com.lingxi.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lingxi.entity.UsageRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 用量记录 Mapper。
 *
 * <p>列表查询走 MyBatis-Plus 条件构造器；汇总、趋势与占比是聚合 SQL，
 * 统一放在 Mapper 中，避免在 Service 层拼列名与函数。</p>
 */
@Mapper
public interface UsageRecordMapper extends BaseMapper<UsageRecord> {

    /**
     * 用量汇总。成功口径为状态码 200-299；成本统计全部调用。
     */
    @Select({"<script>",
            "SELECT COUNT(*) AS total_requests,",
            "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN 1 ELSE 0 END), 0) AS success_requests,",
            "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS total_credits,",
            "COALESCE(SUM(cost_amount), 0) AS total_cost,",
            "COALESCE(AVG(CASE WHEN status_code BETWEEN 200 AND 299 THEN duration_ms END), 0) AS avg_duration_ms,",
            "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN input_tokens ELSE 0 END), 0) AS input_tokens,",
            "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN output_tokens ELSE 0 END), 0) AS output_tokens,",
            "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN cached_tokens ELSE 0 END), 0) AS cached_tokens",
            "FROM usage_record",
            "WHERE deleted = 0",
            "<if test='userId != null'> AND user_id = #{userId}</if>",
            "<if test='service != null'> AND service = #{service}</if>",
            "<if test='operation != null'> AND operation = #{operation}</if>",
            "<if test='model != null'> AND model = #{model}</if>",
            "<if test='statusCode != null'> AND status_code = #{statusCode}</if>",
            "<if test='start != null'> AND created_at &gt;= #{start}</if>",
            "<if test='endExclusive != null'> AND created_at &lt; #{endExclusive}</if>",
            "<if test='keywordLike != null'>",
            "  AND (operation LIKE CONCAT('%', #{keywordLike}, '%')",
            "       OR model LIKE CONCAT('%', #{keywordLike}, '%')",
            "       <if test='userIds != null and userIds.size() > 0'>",
            "       OR user_id IN <foreach collection='userIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>",
            "       </if>)",
            "</if>",
            "</script>"})
    Map<String, Object> selectSummary(@Param("userId") Long userId,
                                      @Param("service") String service,
                                      @Param("operation") String operation,
                                      @Param("model") String model,
                                      @Param("statusCode") Integer statusCode,
                                      @Param("start") LocalDateTime start,
                                      @Param("endExclusive") LocalDateTime endExclusive,
                                      @Param("keywordLike") String keywordLike,
                                      @Param("userIds") List<Long> userIds);

    /**
     * 按日用量趋势。
     */
    @Select({"<script>",
            "SELECT DATE_FORMAT(created_at, '%Y-%m-%d') AS period,",
            "COUNT(*) AS requests,",
            "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits",
            "FROM usage_record",
            "WHERE deleted = 0",
            "<if test='userId != null'> AND user_id = #{userId}</if>",
            "<if test='service != null'> AND service = #{service}</if>",
            "<if test='operation != null'> AND operation = #{operation}</if>",
            "<if test='model != null'> AND model = #{model}</if>",
            "<if test='statusCode != null'> AND status_code = #{statusCode}</if>",
            "<if test='start != null'> AND created_at &gt;= #{start}</if>",
            "<if test='endExclusive != null'> AND created_at &lt; #{endExclusive}</if>",
            "<if test='keywordLike != null'>",
            "  AND (operation LIKE CONCAT('%', #{keywordLike}, '%')",
            "       OR model LIKE CONCAT('%', #{keywordLike}, '%')",
            "       <if test='userIds != null and userIds.size() > 0'>",
            "       OR user_id IN <foreach collection='userIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>",
            "       </if>)",
            "</if>",
            "GROUP BY period ORDER BY period",
            "</script>"})
    List<Map<String, Object>> selectTrend(@Param("userId") Long userId,
                                          @Param("service") String service,
                                          @Param("operation") String operation,
                                          @Param("model") String model,
                                          @Param("statusCode") Integer statusCode,
                                          @Param("start") LocalDateTime start,
                                          @Param("endExclusive") LocalDateTime endExclusive,
                                          @Param("keywordLike") String keywordLike,
                                          @Param("userIds") List<Long> userIds);

    /**
     * 按服务类型汇总调用次数。
     */
    @Select({"<script>",
            "SELECT service AS service, COUNT(*) AS record_count",
            "FROM usage_record",
            "WHERE deleted = 0",
            "<if test='userId != null'> AND user_id = #{userId}</if>",
            "<if test='service != null'> AND service = #{service}</if>",
            "<if test='operation != null'> AND operation = #{operation}</if>",
            "<if test='model != null'> AND model = #{model}</if>",
            "<if test='statusCode != null'> AND status_code = #{statusCode}</if>",
            "<if test='start != null'> AND created_at &gt;= #{start}</if>",
            "<if test='endExclusive != null'> AND created_at &lt; #{endExclusive}</if>",
            "<if test='keywordLike != null'>",
            "  AND (operation LIKE CONCAT('%', #{keywordLike}, '%')",
            "       OR model LIKE CONCAT('%', #{keywordLike}, '%')",
            "       <if test='userIds != null and userIds.size() > 0'>",
            "       OR user_id IN <foreach collection='userIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>",
            "       </if>)",
            "</if>",
            "GROUP BY service ORDER BY service",
            "</script>"})
    List<Map<String, Object>> selectServiceShare(@Param("userId") Long userId,
                                                 @Param("service") String service,
                                                 @Param("operation") String operation,
                                                 @Param("model") String model,
                                                 @Param("statusCode") Integer statusCode,
                                                 @Param("start") LocalDateTime start,
                                                 @Param("endExclusive") LocalDateTime endExclusive,
                                                 @Param("keywordLike") String keywordLike,
                                                 @Param("userIds") List<Long> userIds);

    /**
     * 按渠道聚合今日运营指标，供管理端平台接入页展示。
     *
     * <p>成功口径为状态码 200-299；平均延迟只取成功调用，无成功调用时为 null。</p>
     */
    @Select("SELECT channel_id AS channelId, "
            + "COUNT(*) AS todayCalls, "
            + "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN 1 ELSE 0 END), 0) AS successCalls, "
            + "AVG(CASE WHEN status_code BETWEEN 200 AND 299 THEN duration_ms END) AS avgLatencyMs "
            + "FROM usage_record "
            + "WHERE deleted = 0 AND channel_id IS NOT NULL AND created_at >= #{dayStart} "
            + "GROUP BY channel_id")
    List<Map<String, Object>> selectChannelStats(@Param("dayStart") LocalDateTime dayStart);

    /**
     * 近 1 小时调用汇总，供管理端实时监控展示延迟与错误率。
     */
    @Select("SELECT COUNT(*) AS total_requests, "
            + "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN 1 ELSE 0 END), 0) AS success_requests, "
            + "COALESCE(AVG(CASE WHEN status_code BETWEEN 200 AND 299 THEN duration_ms END), 0) AS avg_duration_ms "
            + "FROM usage_record "
            + "WHERE deleted = 0 AND created_at >= #{start}")
    Map<String, Object> selectRecentSummary(@Param("start") LocalDateTime start);

    /**
     * 近 5 分钟有调用记录的去重账号数。
     */
    @Select("SELECT COUNT(DISTINCT user_id) FROM usage_record "
            + "WHERE deleted = 0 AND user_id IS NOT NULL AND created_at >= #{start}")
    long countRecentUsers(@Param("start") LocalDateTime start);

    /**
     * 近 24 小时按小时聚合调用趋势；无数据的小时由服务层补零。
     */
    @Select("SELECT DATE_FORMAT(created_at, '%H:00') AS period, "
            + "COUNT(*) AS requests, "
            + "COALESCE(SUM(CASE WHEN status_code BETWEEN 200 AND 299 THEN charge_credits ELSE 0 END), 0) AS credits "
            + "FROM usage_record "
            + "WHERE deleted = 0 AND created_at >= #{start} AND created_at < #{endExclusive} "
            + "GROUP BY period")
    List<Map<String, Object>> selectHourlyTrend(@Param("start") LocalDateTime start,
                                                @Param("endExclusive") LocalDateTime endExclusive);
}

package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 模型调用用量记录实体，对应表 usage_record。
 *
 * <p>用量是计费与对账的审计数据：tokens、成本与扣费字段一经写入不允许修改，
 * 管理端只能补录或对误录记录做逻辑删除。</p>
 */
@Data
@TableName("usage_record")
public class UsageRecord {

    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 调用用户 ID */
    private Long userId;

    /** 请求幂等键，全局唯一 */
    private String requestId;

    /** 服务类型：CHAT / IMAGE / VIDEO / MUSIC */
    private String service;

    /** 接口操作，如 chat/completions */
    private String operation;

    /** 模型标识 */
    private String model;

    /** 上游返回状态码 */
    private Integer statusCode;

    /** 耗时（毫秒） */
    private Integer durationMs;

    /** 输入 tokens */
    private Integer inputTokens;

    /** 输出 tokens（含推理 tokens） */
    private Integer outputTokens;

    /** 缓存输入 tokens */
    private Integer cachedTokens;

    /** 非对话类计费量（张 / 秒 / 首） */
    private BigDecimal unitCount;

    /** 上游成本（积分口径） */
    private BigDecimal costAmount;

    /** 用户实际扣减积分 */
    private BigDecimal chargeCredits;

    /** 扣费后余额 */
    private BigDecimal balanceAfter;

    /** 实际命中的渠道 ID */
    private Long channelId;

    /** 失败原因摘要 */
    private String errorMessage;

    /** 调用时间 */
    private LocalDateTime createdAt;

    /** 逻辑删除标记：0 正常，1 已删除 */
    @TableLogic
    private Integer deleted;
}

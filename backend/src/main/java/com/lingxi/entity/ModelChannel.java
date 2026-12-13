package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 上游模型渠道实体，对应表 model_channel。
 *
 * <p>上游 Key 仅以 AES-GCM 密文落库，任何查询接口都不返回明文；
 * 明文只在网关发起上游请求时于后端内存中解密。</p>
 */
@Data
@TableName("model_channel")
public class ModelChannel {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 渠道名称 */
    private String name;

    /** 上游服务商 */
    private String provider;

    /** OpenAI 兼容接口根地址 */
    private String baseUrl;

    /** 上游模型标识 */
    private String model;

    /** 加密后的上游 Key */
    private String apiKeyEncrypted;

    /** 仅用于展示的 Key 掩码 */
    private String apiKeyPreview;

    /** 路由权重 */
    private Integer weight;

    /** 每分钟请求数配置，一期仅保存与展示，不参与运行时限流 */
    private Integer rpm;

    /** 最大并发配置，一期仅保存与展示，不参与运行时限流 */
    private Integer concurrency;

    /** 失败重试配置，一期仅保存与展示，不参与运行时调用 */
    private Integer retries;

    /** 健康状态：HEALTHY / UNHEALTHY */
    private String healthStatus;

    /** 启用：1 是 / 0 否 */
    private Integer enabled;

    /** 上游调用超时（秒） */
    private Integer timeoutSeconds;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}

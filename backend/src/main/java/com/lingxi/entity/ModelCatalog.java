package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 模型目录实体，对应表 model_catalog。决定前台展示哪些模型与展示价。
 */
@Data
@TableName("model_catalog")
public class ModelCatalog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 模型标识（slug） */
    private String modelKey;

    /** 展示名称 */
    private String name;

    /** 应用/图标 key */
    private String appKey;

    private String vendor;

    /** 上游平台名 */
    private String provider;

    /** chat / image / video / music */
    private String category;

    /** 能力标签，逗号分隔 */
    private String capabilities;

    private String unit;

    private BigDecimal price;

    private BigDecimal multiplier;

    private String context;

    /** 默认温度 */
    private BigDecimal defaultTemp;

    /** 最大输出 */
    private Integer maxOutput;

    private Integer sort;

    private String description;

    private Integer recommended;

    /** 1 上架 / 0 下架 */
    private Integer enabled;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}

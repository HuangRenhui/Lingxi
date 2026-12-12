package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 系统设置实体，对应表 system_setting。
 *
 * <p>配置以键值对落库，服务层负责归一化为强类型视图；运行时策略是否生效由后续迭代接入。</p>
 */
@Data
@TableName("system_setting")
public class SystemSetting {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 设置键 */
    private String settingKey;

    /** 设置值，统一以字符串保存 */
    private String settingValue;

    /** 设置分类：GENERAL / REGISTRATION / RUNTIME */
    private String category;

    /** 设置说明 */
    private String description;

    /** 最后更新人 */
    private String updatedBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}

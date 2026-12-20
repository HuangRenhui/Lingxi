package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 应用与工具开关实体，对应表 application_switch。
 *
 * <p>按 appKey 存一条记录；表中无记录表示应用默认启用，仅显式关闭的应用落库。</p>
 */
@Data
@TableName("application_switch")
public class ApplicationSwitch {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 应用/工具 key，与前端 config/tools 中的 key 对应 */
    private String appKey;

    /** 1 启用 / 0 停用 */
    private Integer enabled;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}

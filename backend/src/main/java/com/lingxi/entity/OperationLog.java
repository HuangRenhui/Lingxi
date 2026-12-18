package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理端操作日志实体，对应表 operation_log。
 *
 * <p>由管理端写请求拦截器统一写入，记录操作人、模块、动作、对象、结果、IP 与耗时。</p>
 */
@Data
@TableName("operation_log")
public class OperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人用户 ID */
    private Long operatorId;

    /** 操作人用户名 */
    private String operator;

    /** 后台模块 */
    private String module;

    /** 操作动作 */
    private String action;

    /** 操作对象或请求路径 */
    private String target;

    /** 来源 IP */
    private String ip;

    /** SUCCESS / FAILED */
    private String result;

    /** 请求说明或异常摘要 */
    private String detail;

    /** 耗时（毫秒） */
    private Integer durationMs;

    private LocalDateTime createdAt;

    @TableLogic
    private Integer deleted;
}

package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 任务可调用的连接器授权。
 */
@Data
@TableName("ai_task_mcp_auth")
public class AiTaskMcpAuth {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long taskId;

    private Long userId;

    private Long mcpId;

    private String mcpName;

    private LocalDateTime createdAt;

    @TableLogic
    private Integer deleted;
}

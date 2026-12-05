package com.lingxi.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 任务可调用的技能授权。
 */
@Data
@TableName("ai_task_skill_auth")
public class AiTaskSkillAuth {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long taskId;

    private Long userId;

    private Long skillId;

    private String skillName;

    private LocalDateTime createdAt;

    @TableLogic
    private Integer deleted;
}

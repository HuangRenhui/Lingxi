package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.TaskToolAuthRequest;
import com.lingxi.entity.AiTaskMcpAuth;
import com.lingxi.entity.AiTaskSkillAuth;
import com.lingxi.mapper.AiTaskMcpAuthMapper;
import com.lingxi.mapper.AiTaskSkillAuthMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.AgentTaskService;
import com.lingxi.service.ConnectorService;
import com.lingxi.service.SkillService;
import com.lingxi.service.TaskToolAuthService;
import com.lingxi.vo.ConnectorVO;
import com.lingxi.vo.SkillVO;
import com.lingxi.vo.TaskToolAuthVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 任务工具授权服务实现。
 */
@Service
@RequiredArgsConstructor
public class TaskToolAuthServiceImpl implements TaskToolAuthService {

    private final AiTaskSkillAuthMapper skillAuthMapper;
    private final AiTaskMcpAuthMapper mcpAuthMapper;
    private final AgentTaskService agentTaskService;
    private final SkillService skillService;
    private final ConnectorService connectorService;

    @Override
    public List<TaskToolAuthVO> list(Long taskId) {
        agentTaskService.get(taskId);
        return listActiveForRun(SecurityUtils.getUserId(), taskId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void grant(Long taskId, TaskToolAuthRequest request) {
        agentTaskService.get(taskId);
        String type = normalize(request.getType());
        Long targetId = request.getTargetId();
        if (targetId == null || targetId <= 0) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        if ("SKILL".equals(type)) {
            SkillVO skill = skillService.get(targetId);
            requireEnabled(skill.getStatus());
            Long exists = skillAuthMapper.selectCount(new LambdaQueryWrapper<AiTaskSkillAuth>()
                    .eq(AiTaskSkillAuth::getTaskId, taskId)
                    .eq(AiTaskSkillAuth::getSkillId, targetId));
            if (exists != null && exists > 0) {
                return;
            }
            AiTaskSkillAuth auth = new AiTaskSkillAuth();
            auth.setTaskId(taskId);
            auth.setUserId(SecurityUtils.getUserId());
            auth.setSkillId(targetId);
            auth.setSkillName(skill.getName() == null ? "" : skill.getName());
            skillAuthMapper.insert(auth);
            return;
        }
        ConnectorVO connector = connectorService.get(targetId);
        requireEnabled(connector.getStatus());
        Long exists = mcpAuthMapper.selectCount(new LambdaQueryWrapper<AiTaskMcpAuth>()
                .eq(AiTaskMcpAuth::getTaskId, taskId)
                .eq(AiTaskMcpAuth::getMcpId, targetId));
        if (exists != null && exists > 0) {
            return;
        }
        AiTaskMcpAuth auth = new AiTaskMcpAuth();
        auth.setTaskId(taskId);
        auth.setUserId(SecurityUtils.getUserId());
        auth.setMcpId(targetId);
        auth.setMcpName(connector.getName() == null ? "" : connector.getName());
        mcpAuthMapper.insert(auth);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long taskId, String type, Long targetId) {
        agentTaskService.get(taskId);
        String normalized = normalize(type);
        if ("SKILL".equals(normalized)) {
            skillAuthMapper.update(null, new LambdaUpdateWrapper<AiTaskSkillAuth>()
                    .eq(AiTaskSkillAuth::getTaskId, taskId)
                    .eq(AiTaskSkillAuth::getUserId, SecurityUtils.getUserId())
                    .eq(AiTaskSkillAuth::getSkillId, targetId)
                    .set(AiTaskSkillAuth::getDeleted, 1));
            return;
        }
        mcpAuthMapper.update(null, new LambdaUpdateWrapper<AiTaskMcpAuth>()
                .eq(AiTaskMcpAuth::getTaskId, taskId)
                .eq(AiTaskMcpAuth::getUserId, SecurityUtils.getUserId())
                .eq(AiTaskMcpAuth::getMcpId, targetId)
                .set(AiTaskMcpAuth::getDeleted, 1));
    }

    @Override
    public List<TaskToolAuthVO> listActiveForRun(Long userId, Long taskId) {
        List<TaskToolAuthVO> result = new ArrayList<>();
        skillAuthMapper.selectList(new LambdaQueryWrapper<AiTaskSkillAuth>()
                        .eq(AiTaskSkillAuth::getUserId, userId)
                        .eq(AiTaskSkillAuth::getTaskId, taskId)
                        .orderByAsc(AiTaskSkillAuth::getId))
                .forEach(auth -> {
                    TaskToolAuthVO vo = new TaskToolAuthVO();
                    vo.setType("SKILL");
                    vo.setTargetId(auth.getSkillId());
                    vo.setTargetName(auth.getSkillName());
                    vo.setCreatedAt(auth.getCreatedAt());
                    result.add(vo);
                });
        mcpAuthMapper.selectList(new LambdaQueryWrapper<AiTaskMcpAuth>()
                        .eq(AiTaskMcpAuth::getUserId, userId)
                        .eq(AiTaskMcpAuth::getTaskId, taskId)
                        .orderByAsc(AiTaskMcpAuth::getId))
                .forEach(auth -> {
                    TaskToolAuthVO vo = new TaskToolAuthVO();
                    vo.setType("MCP");
                    vo.setTargetId(auth.getMcpId());
                    vo.setTargetName(auth.getMcpName());
                    vo.setCreatedAt(auth.getCreatedAt());
                    result.add(vo);
                });
        return result;
    }

    private String normalize(String type) {
        if (type == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        String normalized = type.trim().toUpperCase(Locale.ROOT);
        if (!"SKILL".equals(normalized) && !"MCP".equals(normalized)) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        return normalized;
    }

    private void requireEnabled(Integer status) {
        if (!Integer.valueOf(1).equals(status)) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "工具未启用");
        }
    }
}

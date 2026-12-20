package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.entity.AiTask;
import com.lingxi.entity.AiTaskRun;
import com.lingxi.entity.AiTaskRunStep;
import com.lingxi.entity.SysUser;
import com.lingxi.mapper.AiTaskMapper;
import com.lingxi.mapper.AiTaskRunMapper;
import com.lingxi.mapper.AiTaskRunStepMapper;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.schedule.PromptRenderer;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.TaskRunService;
import com.lingxi.vo.AdminTaskRunVO;
import com.lingxi.vo.PageResult;
import com.lingxi.vo.TaskRunStepVO;
import com.lingxi.vo.TaskRunVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 任务运行实例服务实现。
 */
@Service
@RequiredArgsConstructor
public class TaskRunServiceImpl implements TaskRunService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AiTaskRunMapper aiTaskRunMapper;
    private final AiTaskRunStepMapper aiTaskRunStepMapper;
    private final AiTaskMapper aiTaskMapper;
    private final SysUserMapper sysUserMapper;
    private final PromptRenderer promptRenderer;

    @Override
    @Transactional(readOnly = true)
    public PageResult<AdminTaskRunVO> listQueue(int page, int size, String status) {
        requireAdmin();
        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        String statusFilter = normalize(status);
        if (statusFilter != null && !isAllowed(statusFilter,
                "PENDING", "RUNNING", "SUCCESS", "FAILED", "ROUND_LIMIT", "CANCELLED")) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        Page<AiTaskRun> result = aiTaskRunMapper.selectPage(new Page<>(current, pageSize),
                new LambdaQueryWrapper<AiTaskRun>()
                        .eq(statusFilter != null, AiTaskRun::getStatus, statusFilter)
                        .orderByDesc(AiTaskRun::getId));
        List<AiTaskRun> runs = result.getRecords();
        Map<Long, AiTask> tasks = loadTasks(runs);
        Map<Long, String> userNames = loadUserNames(runs);
        List<AdminTaskRunVO> records = runs.stream()
                .map(run -> toQueueVO(run, tasks, userNames))
                .collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), current, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelByAdmin(Long id) {
        requireAdmin();
        AiTaskRun run = id == null ? null : aiTaskRunMapper.selectById(id);
        if (run == null) {
            throw new BusinessException(ResultCode.TASK_NOT_FOUND);
        }
        if (!"PENDING".equals(run.getStatus()) && !"RUNNING".equals(run.getStatus())) {
            throw new BusinessException(ResultCode.TASK_STATUS_INVALID);
        }
        int affected = aiTaskRunMapper.update(null, new LambdaUpdateWrapper<AiTaskRun>()
                .eq(AiTaskRun::getId, id)
                .in(AiTaskRun::getStatus, "PENDING", "RUNNING")
                .set(AiTaskRun::getStatus, "CANCELLED")
                .set(AiTaskRun::getFinishedAt, LocalDateTime.now()));
        if (affected != 1) {
            throw new BusinessException(ResultCode.TASK_STATUS_INVALID);
        }
    }

    @Override
    public PageResult<TaskRunVO> listMine(int page, int size, String status, String triggerType) {
        long current = Math.max(1, page);
        long pageSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        String statusFilter = normalize(status);
        String triggerFilter = normalize(triggerType);
        if (statusFilter != null && !isAllowed(statusFilter,
                "PENDING", "RUNNING", "SUCCESS", "FAILED", "ROUND_LIMIT", "CANCELLED")) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        if (triggerFilter != null && !isAllowed(triggerFilter, "SCHEDULE", "MANUAL")) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        LambdaQueryWrapper<AiTaskRun> wrapper = new LambdaQueryWrapper<AiTaskRun>()
                .eq(AiTaskRun::getUserId, SecurityUtils.getUserId())
                .eq(statusFilter != null, AiTaskRun::getStatus, statusFilter)
                .eq(triggerFilter != null, AiTaskRun::getTriggerType, triggerFilter)
                .orderByDesc(AiTaskRun::getId);
        Page<AiTaskRun> result = aiTaskRunMapper.selectPage(new Page<>(current, pageSize), wrapper);
        Set<Long> taskIds = result.getRecords().stream()
                .map(AiTaskRun::getTaskId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<Long, String> taskNames = taskIds.isEmpty()
                ? Collections.emptyMap()
                : aiTaskMapper.selectBatchIds(taskIds).stream()
                        .collect(Collectors.toMap(AiTask::getId,
                                task -> task.getName() == null ? "" : task.getName(),
                                (first, ignored) -> first));
        List<TaskRunVO> records = result.getRecords().stream()
                .map(run -> toVO(run, taskNames.get(run.getTaskId())))
                .collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), current, pageSize);
    }

    @Override
    public TaskRunVO get(Long id) {
        AiTaskRun run = getEntity(id);
        if (!SecurityUtils.getUserId().equals(run.getUserId())) {
            throw new BusinessException(ResultCode.TASK_NOT_OWNED);
        }
        AiTask task = aiTaskMapper.selectById(run.getTaskId());
        return toVO(run, task == null ? null : task.getName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskRunVO createManualRun(Long taskId) {
        AiTask task = getOwnedTask(taskId);
        LocalDateTime now = LocalDateTime.now();
        long runCount = (task.getRunCount() == null ? 0 : task.getRunCount()) + 1;
        aiTaskMapper.update(null, new LambdaUpdateWrapper<AiTask>()
                .eq(AiTask::getId, task.getId())
                .set(AiTask::getRunCount, runCount)
                .set(AiTask::getLastRunAt, now)
                .set(AiTask::getUpdatedAt, now));

        AiTaskRun run = new AiTaskRun();
        run.setTaskId(task.getId());
        run.setUserId(task.getUserId());
        run.setStatus("PENDING");
        run.setChannel("LOCAL".equals(task.getRunLocation()) ? "LOCAL_RUNNER" : "CLOUD_WORKER");
        run.setTriggerType("MANUAL");
        run.setRounds(0);
        run.setPromptFinal(promptRenderer.render(task, runCount, now));
        aiTaskRunMapper.insert(run);
        return toVO(run, task.getName());
    }

    @Override
    public AiTaskRun getEntity(Long id) {
        AiTaskRun run = aiTaskRunMapper.selectById(id);
        if (run == null) {
            throw new BusinessException(ResultCode.TASK_NOT_FOUND);
        }
        return run;
    }

    @Override
    public AiTask getTask(Long id) {
        AiTask task = aiTaskMapper.selectById(id);
        if (task == null) {
            throw new BusinessException(ResultCode.TASK_NOT_FOUND);
        }
        return task;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean claim(Long runId) {
        int affected = aiTaskRunMapper.update(null, new LambdaUpdateWrapper<AiTaskRun>()
                .eq(AiTaskRun::getId, runId)
                .eq(AiTaskRun::getStatus, "PENDING")
                .set(AiTaskRun::getStatus, "RUNNING")
                .set(AiTaskRun::getStartedAt, LocalDateTime.now()));
        return affected > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishSuccess(Long runId, String summary, int rounds) {
        LocalDateTime now = LocalDateTime.now();
        aiTaskRunMapper.update(null, new LambdaUpdateWrapper<AiTaskRun>()
                .eq(AiTaskRun::getId, runId)
                .eq(AiTaskRun::getStatus, "RUNNING")
                .set(AiTaskRun::getStatus, "SUCCESS")
                .set(AiTaskRun::getRounds, rounds)
                .set(AiTaskRun::getResultSummary, summary)
                .set(AiTaskRun::getError, null)
                .set(AiTaskRun::getFinishedAt, now));
        AiTaskRun run = aiTaskRunMapper.selectById(runId);
        if (run != null && StringUtils.hasText(summary)) {
            aiTaskMapper.update(null, new LambdaUpdateWrapper<AiTask>()
                    .eq(AiTask::getId, run.getTaskId())
                    .set(AiTask::getLastOutput, summary)
                    .set(AiTask::getUpdatedAt, now));
        }
    }

    @Override
    public void finishFailure(Long runId, String error) {
        finishFailure(runId, error, 1);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishFailure(Long runId, String error, int rounds) {
        aiTaskRunMapper.update(null, new LambdaUpdateWrapper<AiTaskRun>()
                .eq(AiTaskRun::getId, runId)
                .eq(AiTaskRun::getStatus, "RUNNING")
                .set(AiTaskRun::getStatus, "FAILED")
                .set(AiTaskRun::getRounds, Math.max(1, rounds))
                .set(AiTaskRun::getError, truncate(error, 1024))
                .set(AiTaskRun::getFinishedAt, LocalDateTime.now()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishRoundLimit(Long runId, String summary, int rounds) {
        LocalDateTime now = LocalDateTime.now();
        aiTaskRunMapper.update(null, new LambdaUpdateWrapper<AiTaskRun>()
                .eq(AiTaskRun::getId, runId)
                .eq(AiTaskRun::getStatus, "RUNNING")
                .set(AiTaskRun::getStatus, "ROUND_LIMIT")
                .set(AiTaskRun::getRounds, Math.max(1, rounds))
                .set(AiTaskRun::getResultSummary, summary)
                .set(AiTaskRun::getError, "达到最大轮次")
                .set(AiTaskRun::getFinishedAt, now));
        AiTaskRun run = aiTaskRunMapper.selectById(runId);
        if (run != null && StringUtils.hasText(summary)) {
            aiTaskMapper.update(null, new LambdaUpdateWrapper<AiTask>()
                    .eq(AiTask::getId, run.getTaskId())
                    .set(AiTask::getLastOutput, summary)
                    .set(AiTask::getUpdatedAt, now));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addStep(Long runId, int roundNo, String role, String content,
                        String toolType, Long toolId, String toolName) {
        AiTaskRunStep step = new AiTaskRunStep();
        step.setRunId(runId);
        step.setRoundNo(Math.max(0, roundNo));
        step.setRole(role);
        step.setContent(truncate(content, 12000));
        step.setToolType(toolType);
        step.setToolId(toolId);
        step.setToolName(toolName);
        aiTaskRunStepMapper.insert(step);
    }

    @Override
    public List<TaskRunStepVO> listSteps(Long runId) {
        AiTaskRun run = getEntity(runId);
        if (!SecurityUtils.getUserId().equals(run.getUserId())) {
            throw new BusinessException(ResultCode.TASK_NOT_OWNED);
        }
        return aiTaskRunStepMapper.selectList(new LambdaQueryWrapper<AiTaskRunStep>()
                        .eq(AiTaskRunStep::getRunId, runId)
                        .orderByAsc(AiTaskRunStep::getRoundNo, AiTaskRunStep::getId))
                .stream()
                .map(step -> {
                    TaskRunStepVO vo = new TaskRunStepVO();
                    vo.setId(step.getId());
                    vo.setRoundNo(step.getRoundNo());
                    vo.setRole(step.getRole());
                    vo.setContent(step.getContent());
                    vo.setToolType(step.getToolType());
                    vo.setToolId(step.getToolId());
                    vo.setToolName(step.getToolName());
                    vo.setCreatedAt(step.getCreatedAt());
                    return vo;
                })
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int recoverStaleRuns(LocalDateTime threshold) {
        return aiTaskRunMapper.update(null, new LambdaUpdateWrapper<AiTaskRun>()
                .eq(AiTaskRun::getStatus, "RUNNING")
                .lt(AiTaskRun::getStartedAt, threshold)
                .set(AiTaskRun::getStatus, "FAILED")
                .set(AiTaskRun::getError, "执行超时未完成")
                .set(AiTaskRun::getFinishedAt, LocalDateTime.now()));
    }

    @Override
    public List<Long> listPendingIds(int limit) {
        List<AiTaskRun> runs = aiTaskRunMapper.selectList(new LambdaQueryWrapper<AiTaskRun>()
                .eq(AiTaskRun::getStatus, "PENDING")
                .orderByAsc(AiTaskRun::getId)
                .last("LIMIT " + Math.max(1, Math.min(limit, MAX_PAGE_SIZE))));
        return runs.stream().map(AiTaskRun::getId).collect(Collectors.toList());
    }

    @Override
    public int countRunningByUser(Long userId) {
        if (userId == null) {
            return 0;
        }
        Long count = aiTaskRunMapper.selectCount(new LambdaQueryWrapper<AiTaskRun>()
                .eq(AiTaskRun::getUserId, userId)
                .eq(AiTaskRun::getStatus, "RUNNING"));
        return count == null ? 0 : count.intValue();
    }

    private AiTask getOwnedTask(Long id) {
        AiTask task = aiTaskMapper.selectById(id);
        if (task == null) {
            throw new BusinessException(ResultCode.TASK_NOT_FOUND);
        }
        if (!SecurityUtils.getUserId().equals(task.getUserId())) {
            throw new BusinessException(ResultCode.TASK_NOT_OWNED);
        }
        return task;
    }

    private Map<Long, AiTask> loadTasks(List<AiTaskRun> runs) {
        Set<Long> ids = runs.stream().map(AiTaskRun::getTaskId)
                .filter(id -> id != null).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, AiTask> tasks = new HashMap<>();
        for (AiTask task : aiTaskMapper.selectBatchIds(ids)) {
            tasks.put(task.getId(), task);
        }
        return tasks;
    }

    private Map<Long, String> loadUserNames(List<AiTaskRun> runs) {
        Set<Long> ids = runs.stream().map(AiTaskRun::getUserId)
                .filter(id -> id != null).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, String> names = new HashMap<>();
        for (SysUser user : sysUserMapper.selectBatchIds(ids)) {
            names.put(user.getId(), StringUtils.hasText(user.getNickname()) ? user.getNickname() : user.getUsername());
        }
        return names;
    }

    private AdminTaskRunVO toQueueVO(AiTaskRun run, Map<Long, AiTask> tasks, Map<Long, String> userNames) {
        AdminTaskRunVO vo = new AdminTaskRunVO();
        vo.setId(run.getId());
        AiTask task = tasks.get(run.getTaskId());
        vo.setName(task == null ? "任务 #" + run.getTaskId()
                : (StringUtils.hasText(task.getName()) ? task.getName() : "任务 #" + run.getTaskId()));
        vo.setUser(userNames.getOrDefault(run.getUserId(), "用户 #" + run.getUserId()));
        int maxRounds = task == null || task.getMaxRounds() == null ? 0 : task.getMaxRounds();
        vo.setRound((run.getRounds() == null ? 0 : run.getRounds()) + " / " + maxRounds);
        vo.setStatus(run.getStatus());
        vo.setStartedAt(run.getStartedAt());
        vo.setDuration(durationOf(run));
        vo.setLocation("LOCAL_RUNNER".equals(run.getChannel()) ? "本机" : "云端");
        return vo;
    }

    private String durationOf(AiTaskRun run) {
        if (run.getStartedAt() == null) {
            return "—";
        }
        java.time.Duration duration = java.time.Duration.between(
                run.getStartedAt(), run.getFinishedAt() == null ? LocalDateTime.now() : run.getFinishedAt());
        long seconds = Math.max(0, duration.getSeconds());
        return (seconds / 60) + "m " + String.format(java.util.Locale.ROOT, "%02ds", seconds % 60);
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }

    private TaskRunVO toVO(AiTaskRun run, String taskName) {
        TaskRunVO vo = new TaskRunVO();
        vo.setId(run.getId());
        vo.setTaskId(run.getTaskId());
        vo.setTaskName(taskName);
        vo.setStatus(run.getStatus());
        vo.setChannel(run.getChannel());
        vo.setTriggerType(run.getTriggerType());
        vo.setRounds(run.getRounds());
        vo.setPromptFinal(run.getPromptFinal());
        vo.setResultSummary(run.getResultSummary());
        vo.setError(run.getError());
        vo.setStartedAt(run.getStartedAt());
        vo.setFinishedAt(run.getFinishedAt());
        vo.setCreatedAt(run.getCreatedAt());
        return vo;
    }

    private String normalize(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return "ALL".equals(normalized) ? null : normalized;
    }

    private boolean isAllowed(String value, String... allowed) {
        for (String item : allowed) {
            if (item.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String normalized = value.replaceAll("[\\r\\n]+", " ").trim();
        return normalized.length() <= max ? normalized : normalized.substring(0, max);
    }
}

package com.lingxi.service.impl;

import com.lingxi.common.BusinessException;
import com.lingxi.vo.AdminTaskVO;
import com.lingxi.vo.PageResult;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.TaskCreateRequest;
import com.lingxi.dto.TaskUpdateRequest;
import com.lingxi.entity.AiTask;
import com.lingxi.entity.AiTaskRun;
import com.lingxi.entity.SysUser;
import com.lingxi.entity.UserDevice;
import com.lingxi.mapper.AiTaskMapper;
import com.lingxi.mapper.AiTaskRunMapper;
import com.lingxi.mapper.SysUserMapper;
import com.lingxi.mapper.UserDeviceMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.AgentTaskService;
import com.lingxi.service.SensitiveWordService;
import com.lingxi.service.SystemSettingService;
import com.lingxi.vo.SystemSettingVO;
import com.lingxi.vo.TaskVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.BeanUtils;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 定时任务服务实现。
 *
 * <p>当前仅落地任务定义管理；调度触发、Agent 编排循环、Skills/MCP 授权执行
 * 属于 B7 后续里程碑（见 docs/架构设计.md）。</p>
 */
@Service
public class AgentTaskServiceImpl implements AgentTaskService {

    private static final Set<String> RUN_LOCATIONS = new HashSet<>(Arrays.asList("CLOUD", "LOCAL"));
    private static final Set<String> SCHEDULE_TYPES =
            new HashSet<>(Arrays.asList("INTERVAL", "HOURLY", "DAILY", "WEEKLY", "CRON"));

    private final AiTaskMapper aiTaskMapper;
    private final UserDeviceMapper userDeviceMapper;
    private final SensitiveWordService sensitiveWordService;
    private final SysUserMapper sysUserMapper;
    private final AiTaskRunMapper aiTaskRunMapper;
    private final SystemSettingService systemSettingService;

    public AgentTaskServiceImpl(AiTaskMapper aiTaskMapper,
                                UserDeviceMapper userDeviceMapper,
                                SensitiveWordService sensitiveWordService,
                                SysUserMapper sysUserMapper,
                                AiTaskRunMapper aiTaskRunMapper,
                                SystemSettingService systemSettingService) {
        this.aiTaskMapper = aiTaskMapper;
        this.userDeviceMapper = userDeviceMapper;
        this.sensitiveWordService = sensitiveWordService;
        this.sysUserMapper = sysUserMapper;
        this.aiTaskRunMapper = aiTaskRunMapper;
        this.systemSettingService = systemSettingService;
    }

    @Override
    public PageResult<TaskVO> listMine(int page, int size) {
        // page/size 由调用方传入：page 至少 1，size 默认 20 且最多 100，避免一次拉取全量任务。
        int current = Math.max(page, 1);
        int pageSize = size < 1 ? 20 : Math.min(size, 100);
        // 查询条件强制带上 userId，保证用户只能看到自己的任务；
        // 以创建时间倒序为主，id 作为创建时间相同时的稳定兜底排序。
        Long userId = SecurityUtils.getUserId();
        Page<AiTask> result = aiTaskMapper.selectPage(new Page<>(current, pageSize),
                new LambdaQueryWrapper<AiTask>()
                        .eq(AiTask::getUserId, userId)
                        .orderByDesc(AiTask::getCreatedAt)
                        .orderByDesc(AiTask::getId));
        // 响应结构保持为 List，只返回当前页记录。
        List<TaskVO> records = result.getRecords().stream().map(this::toVO).collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), current, pageSize);
    }

    @Override
    public TaskVO get(Long id) {
        return toVO(getOwnedTask(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskVO create(TaskCreateRequest request) {
        AiTask task = new AiTask();
        // 任务归属只取自登录态，避免前端伪造 userId 把任务挂到他人名下。
        task.setUserId(SecurityUtils.getUserId());
        task.setName(request.getName().trim());
        task.setPromptTemplate(request.getPromptTemplate());
        task.setModel(request.getModel());
        // 可选字段统一在这里补默认值，保证后续调度器读取任务时字段完整；
        // 未显式传入的时区/最大轮次取系统设置的运行时默认值，配置未就绪时回退内置值；
        // 补值后仍会经过 validate 校验，非法组合不会被保存。
        SystemSettingVO settings = systemSettingService.getRuntime();
        String defaultTimezone = settings != null && StringUtils.hasText(settings.getDefaultTimezone())
                ? settings.getDefaultTimezone() : "Asia/Shanghai";
        int defaultMaxRounds = settings != null && settings.getMaxRounds() > 0
                ? settings.getMaxRounds() : 50;
        task.setRunLocation(defaultIfBlank(request.getRunLocation(), "CLOUD"));
        task.setDeviceId("LOCAL".equals(task.getRunLocation()) ? request.getDeviceId() : null);
        task.setTimezone(defaultIfBlank(request.getTimezone(), defaultTimezone));
        task.setScheduleType(defaultIfBlank(request.getScheduleType(), "DAILY"));
        task.setCronExpr(request.getCronExpr());
        task.setIntervalMinutes(request.getIntervalMinutes() == null ? 60 : request.getIntervalMinutes());
        task.setExecuteTime(defaultIfBlank(request.getExecuteTime(), "09:00"));
        task.setWeekDays(request.getWeekDays());
        task.setJitterSeconds(request.getJitterSeconds() == null ? 0 : request.getJitterSeconds());
        task.setMaxRounds(request.getMaxRounds() == null ? defaultMaxRounds : request.getMaxRounds());
        task.setStatus("ENABLED");
        task.setRunCount(0L);
        task.setDeleted(0);

        validate(task);
        sensitiveWordService.checkContent(task.getName(), task.getPromptTemplate());
        aiTaskMapper.insert(task);
        return toVO(aiTaskMapper.selectById(task.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskVO update(Long id, TaskUpdateRequest request) {
        // 先做归属校验，防止用户通过猜测 id 修改他人任务。
        AiTask task = getOwnedTask(id);
        // 记录读取时的状态，作为条件更新的乐观校验条件，避免并发覆盖他人的状态切换。
        String expectedStatus = task.getStatus();
        // 只把请求中显式传入的字段写进 SET 子句。整实体 update 会把读取时的
        // runCount/lastRunAt/nextRunAt/lastOutput 一并写回，调度器更新运行态后会丢数据。
        LambdaUpdateWrapper<AiTask> update = new LambdaUpdateWrapper<AiTask>()
                .eq(AiTask::getId, id)
                .eq(AiTask::getUserId, SecurityUtils.getUserId())
                .eq(AiTask::getStatus, expectedStatus);
        if (request.getName() != null) {
            task.setName(request.getName().trim());
            update.set(AiTask::getName, task.getName());
        }
        if (request.getPromptTemplate() != null) {
            task.setPromptTemplate(request.getPromptTemplate());
            update.set(AiTask::getPromptTemplate, task.getPromptTemplate());
        }
        if (request.getModel() != null) {
            task.setModel(request.getModel());
            update.set(AiTask::getModel, task.getModel());
        }
        if (request.getRunLocation() != null) {
            task.setRunLocation(request.getRunLocation());
            update.set(AiTask::getRunLocation, task.getRunLocation());
        }
        if (request.getDeviceId() != null
                || (request.getRunLocation() != null && "CLOUD".equals(request.getRunLocation()))) {
            Long deviceId = "LOCAL".equals(task.getRunLocation()) ? request.getDeviceId() : null;
            task.setDeviceId(deviceId);
            update.set(AiTask::getDeviceId, deviceId);
        }
        if (request.getTimezone() != null) {
            task.setTimezone(request.getTimezone());
            update.set(AiTask::getTimezone, task.getTimezone());
        }
        if (request.getScheduleType() != null) {
            task.setScheduleType(request.getScheduleType());
            update.set(AiTask::getScheduleType, task.getScheduleType());
        }
        if (request.getCronExpr() != null) {
            task.setCronExpr(request.getCronExpr());
            update.set(AiTask::getCronExpr, task.getCronExpr());
        }
        if (request.getIntervalMinutes() != null) {
            task.setIntervalMinutes(request.getIntervalMinutes());
            update.set(AiTask::getIntervalMinutes, task.getIntervalMinutes());
        }
        if (request.getExecuteTime() != null) {
            task.setExecuteTime(request.getExecuteTime());
            update.set(AiTask::getExecuteTime, task.getExecuteTime());
        }
        if (request.getWeekDays() != null) {
            task.setWeekDays(request.getWeekDays());
            update.set(AiTask::getWeekDays, task.getWeekDays());
        }
        if (request.getJitterSeconds() != null) {
            task.setJitterSeconds(request.getJitterSeconds());
            update.set(AiTask::getJitterSeconds, task.getJitterSeconds());
        }
        if (request.getMaxRounds() != null) {
            task.setMaxRounds(request.getMaxRounds());
            update.set(AiTask::getMaxRounds, task.getMaxRounds());
        }

        validate(task);
        // 只校验本次提交的文本字段，避免状态/调度变更被历史提示词误拦截
        sensitiveWordService.checkContent(
                request.getName() == null ? null : task.getName(),
                request.getPromptTemplate() == null ? null : task.getPromptTemplate());
        // 条件更新：仅在任务仍处于读取时的状态才允许写入，影响行数为 0 说明期间已被其他请求修改。
        update.set(AiTask::getUpdatedAt, LocalDateTime.now());
        int affected = aiTaskMapper.update(null, update);
        if (affected == 0) {
            throw new BusinessException(ResultCode.TASK_CONCURRENT_MODIFIED);
        }
        return toVO(aiTaskMapper.selectById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        // 归属校验通过后才删除；实体使用 @TableLogic，deleteById 实际执行逻辑删除（UPDATE deleted=1）。
        getOwnedTask(id);
        aiTaskMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskVO updateStatus(Long id, String status) {
        // 状态只允许在启用/停用之间切换，避免出现调度器无法识别的中间状态。
        if (!"ENABLED".equals(status) && !"DISABLED".equals(status)) {
            throw new BusinessException(ResultCode.TASK_STATUS_INVALID);
        }
        AiTask task = getOwnedTask(id);
        String expectedStatus = task.getStatus();
        // 状态未变化时直接返回，避免“值相同导致影响行数为 0”被误判为并发冲突。
        if (status.equals(expectedStatus)) {
            return toVO(task);
        }
        int affected = aiTaskMapper.update(null, new LambdaUpdateWrapper<AiTask>()
                .eq(AiTask::getId, id)
                .eq(AiTask::getUserId, SecurityUtils.getUserId())
                .eq(AiTask::getStatus, expectedStatus)
                // 只更新状态与更新时间，保留调度器维护的运行字段
                .set(AiTask::getStatus, status)
                .set(AiTask::getUpdatedAt, LocalDateTime.now()));
        if (affected == 0) {
            throw new BusinessException(ResultCode.TASK_CONCURRENT_MODIFIED);
        }
        return toVO(aiTaskMapper.selectById(id));
    }

    @Override
    public PageResult<AdminTaskVO> listAdmin(int page, int size, String keyword, String status,
                                              String location, String model) {
        requireAdmin();
        int current = Math.max(page, 1);
        int pageSize = size < 1 ? 20 : Math.min(size, 100);
        String statusFilter = normalizeFilter(status);
        if (statusFilter != null && !isAllowed(statusFilter, "ENABLED", "DISABLED")) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        String locationFilter = normalizeLocation(location);
        String modelFilter = StringUtils.hasText(model) ? model.trim() : null;
        String text = StringUtils.hasText(keyword) ? escapeLike(keyword.trim()) : null;

        // 关键词同时匹配任务名 / 模型 / 归属用户（展示名与登录名）。先用 LIKE 找到匹配用户，
        // 再把用户 ID 作为 OR 条件并入任务查询，保证分页与 total 由 SQL 一次算准。
        List<Long> matchedUserIds = Collections.emptyList();
        if (text != null) {
            matchedUserIds = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                            .like(SysUser::getNickname, text)
                            .or()
                            .like(SysUser::getUsername, text))
                    .stream()
                    .map(SysUser::getId)
                    .collect(Collectors.toList());
        }
        final List<Long> userIds = matchedUserIds;
        Page<AiTask> result = aiTaskMapper.selectPage(new Page<>(current, pageSize),
                new LambdaQueryWrapper<AiTask>()
                        .eq(statusFilter != null, AiTask::getStatus, statusFilter)
                        .eq(locationFilter != null, AiTask::getRunLocation, locationFilter)
                        .eq(modelFilter != null, AiTask::getModel, modelFilter)
                        .and(text != null, wrapper -> wrapper
                                .like(AiTask::getName, text)
                                .or()
                                .like(AiTask::getModel, text)
                                .or(!userIds.isEmpty(), inner -> inner.in(AiTask::getUserId, userIds)))
                        .orderByDesc(AiTask::getCreatedAt)
                        .orderByDesc(AiTask::getId));
        List<AiTask> tasks = result.getRecords();

        Map<Long, SysUser> users = loadUsers(tasks);
        Map<Long, AiTaskRun> lastRuns = loadLastRuns(tasks);
        List<AdminTaskVO> records = tasks.stream()
                .map(task -> toAdminVO(task, users.get(task.getUserId()), lastRuns.get(task.getId())))
                .collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), current, pageSize);
    }

    @Override
    public AdminTaskVO.Stats adminTaskStats() {
        requireAdmin();
        List<AiTask> tasks = aiTaskMapper.selectList(null);
        AdminTaskVO.Stats stats = new AdminTaskVO.Stats();
        stats.setTotal(tasks.size());
        stats.setEnabled(tasks.stream().filter(task -> "ENABLED".equals(task.getStatus())).count());
        stats.setRuns(tasks.stream()
                .mapToLong(task -> task.getRunCount() == null ? 0L : task.getRunCount())
                .sum());
        // 最近一次运行失败的任务数：按任务最近一条运行记录状态统计。
        Map<Long, AiTaskRun> lastRuns = loadLastRuns(tasks);
        stats.setFailing(lastRuns.values().stream()
                .filter(run -> "FAILED".equals(run.getStatus()))
                .count());
        return stats;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminTaskVO updateStatusByAdmin(Long id, String status) {
        requireAdmin();
        if (!"ENABLED".equals(status) && !"DISABLED".equals(status)) {
            throw new BusinessException(ResultCode.TASK_STATUS_INVALID);
        }
        AiTask task = id == null ? null : aiTaskMapper.selectById(id);
        if (task == null) {
            throw new BusinessException(ResultCode.TASK_NOT_FOUND);
        }
        String expectedStatus = task.getStatus();
        if (status.equals(expectedStatus)) {
            Map<Long, SysUser> user = loadUsers(Collections.singletonList(task));
            Map<Long, AiTaskRun> lastRun = loadLastRuns(Collections.singletonList(task));
            return toAdminVO(task, user.get(task.getUserId()), lastRun.get(task.getId()));
        }
        int affected = aiTaskMapper.update(null, new LambdaUpdateWrapper<AiTask>()
                .eq(AiTask::getId, id)
                .eq(AiTask::getStatus, expectedStatus)
                .set(AiTask::getStatus, status)
                .set(AiTask::getUpdatedAt, LocalDateTime.now()));
        if (affected == 0) {
            throw new BusinessException(ResultCode.TASK_CONCURRENT_MODIFIED);
        }
        AiTask updated = aiTaskMapper.selectById(id);
        Map<Long, SysUser> users = loadUsers(Collections.singletonList(updated));
        Map<Long, AiTaskRun> lastRuns = loadLastRuns(Collections.singletonList(updated));
        return toAdminVO(updated, users.get(updated.getUserId()), lastRuns.get(updated.getId()));
    }

    private Map<Long, SysUser> loadUsers(List<AiTask> tasks) {
        Set<Long> userIds = tasks.stream()
                .map(AiTask::getUserId)
                .filter(id -> id != null)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return sysUserMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity(), (first, ignored) -> first));
    }

    private Map<Long, AiTaskRun> loadLastRuns(List<AiTask> tasks) {
        Set<Long> taskIds = tasks.stream()
                .map(AiTask::getId)
                .filter(id -> id != null)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (taskIds.isEmpty()) {
            return Collections.emptyMap();
        }
        // 按 id 倒序取每个任务最近一条运行记录，用于「最近状态」。
        List<AiTaskRun> runs = aiTaskRunMapper.selectList(new LambdaQueryWrapper<AiTaskRun>()
                .in(AiTaskRun::getTaskId, taskIds)
                .orderByDesc(AiTaskRun::getId));
        Map<Long, AiTaskRun> lastRuns = new HashMap<>();
        for (AiTaskRun run : runs) {
            lastRuns.putIfAbsent(run.getTaskId(), run);
        }
        return lastRuns;
    }

    private AdminTaskVO toAdminVO(AiTask task, SysUser user, AiTaskRun lastRun) {
        AdminTaskVO vo = new AdminTaskVO();
        vo.setId(task.getId());
        vo.setName(task.getName());
        vo.setPromptTemplate(task.getPromptTemplate());
        vo.setUser(user == null ? null : user.getNickname());
        vo.setUsername(user == null ? null : user.getUsername());
        vo.setModel(task.getModel());
        vo.setFrequency(frequency(task));
        vo.setLocation("LOCAL".equals(task.getRunLocation()) ? "本机" : "云端");
        vo.setTimezone(task.getTimezone());
        vo.setStatus(task.getStatus());
        vo.setRunCount(task.getRunCount() == null ? 0L : task.getRunCount());
        vo.setLastStatus(lastRun == null ? null : lastRun.getStatus());
        vo.setLastRunAt(lastRun == null ? null : lastRun.getCreatedAt());
        vo.setMaxRounds(task.getMaxRounds());
        vo.setCreatedAt(task.getCreatedAt());
        return vo;
    }

    private String frequency(AiTask task) {
        String type = task.getScheduleType();
        String time = StringUtils.hasText(task.getExecuteTime()) ? task.getExecuteTime() : "09:00";
        if ("INTERVAL".equals(type)) {
            return "每 " + (task.getIntervalMinutes() == null ? 60 : task.getIntervalMinutes()) + " 分钟";
        }
        if ("HOURLY".equals(type)) {
            return "每小时";
        }
        if ("WEEKLY".equals(type)) {
            return "每周 " + (StringUtils.hasText(task.getWeekDays()) ? task.getWeekDays() : "1") + " " + time;
        }
        if ("CRON".equals(type)) {
            return StringUtils.hasText(task.getCronExpr()) ? task.getCronExpr() : "自定义";
        }
        return "每天 " + time;
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private String normalizeFilter(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        return "ALL".equals(normalized) ? null : normalized;
    }

    private String normalizeLocation(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.trim();
        if ("云端".equals(normalized) || "CLOUD".equals(normalized.toUpperCase(Locale.ROOT))) {
            return "CLOUD";
        }
        if ("本机".equals(normalized) || "LOCAL".equals(normalized.toUpperCase(Locale.ROOT))) {
            return "LOCAL";
        }
        throw new BusinessException(ResultCode.PARAM_ERROR);
    }

    private boolean isAllowed(String value, String... allowed) {
        for (String item : allowed) {
            if (item.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private void requireAdmin() {
        if (!"ADMIN".equals(SecurityUtils.getLoginUser().getRole())) {
            throw new BusinessException(ResultCode.ADMIN_REQUIRED);
        }
    }

    private AiTask getOwnedTask(Long id) {
        AiTask task = aiTaskMapper.selectById(id);
        if (task == null) {
            throw new BusinessException(ResultCode.TASK_NOT_FOUND);
        }
        // 水平越权防护：任务存在但归属他人时同样拒绝操作。
        if (!SecurityUtils.getUserId().equals(task.getUserId())) {
            throw new BusinessException(ResultCode.TASK_NOT_OWNED);
        }
        return task;
    }

    private void validate(AiTask task) {
        if (!StringUtils.hasText(task.getName())) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "任务名称不能为空");
        }
        if (!StringUtils.hasText(task.getPromptTemplate())) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "提示词不能为空");
        }
        if (!RUN_LOCATIONS.contains(task.getRunLocation())) {
            throw new BusinessException(ResultCode.TASK_SCHEDULE_INVALID);
        }
        if ("LOCAL".equals(task.getRunLocation())) {
            if (task.getDeviceId() == null) {
                throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "本机执行必须选择设备");
            }
            UserDevice device = userDeviceMapper.selectById(task.getDeviceId());
            if (device == null) {
                throw new BusinessException(ResultCode.DEVICE_NOT_FOUND);
            }
            if (!SecurityUtils.getUserId().equals(device.getUserId())) {
                throw new BusinessException(ResultCode.DEVICE_NOT_OWNED);
            }
        } else {
            task.setDeviceId(null);
        }
        if (!SCHEDULE_TYPES.contains(task.getScheduleType())) {
            throw new BusinessException(ResultCode.TASK_SCHEDULE_INVALID);
        }
        // 时区必须是合法的 IANA 标识，否则调度器无法计算下次执行时间。
        if (!StringUtils.hasText(task.getTimezone())) {
            throw new BusinessException(ResultCode.TASK_SCHEDULE_INVALID, "时区不能为空");
        }
        try {
            ZoneId.of(task.getTimezone());
        } catch (DateTimeException ex) {
            throw new BusinessException(ResultCode.TASK_SCHEDULE_INVALID, "时区不合法: " + task.getTimezone());
        }
        // 不同调度类型依赖的字段不同，这里做类型相关的必填校验，避免保存后调度器无法计算下次执行时间。
        if ("INTERVAL".equals(task.getScheduleType())
                && (task.getIntervalMinutes() == null || task.getIntervalMinutes() < 1)) {
            throw new BusinessException(ResultCode.TASK_SCHEDULE_INVALID, "INTERVAL 模式需要设置间隔分钟数");
        }
        if ("CRON".equals(task.getScheduleType()) && !StringUtils.hasText(task.getCronExpr())) {
            throw new BusinessException(ResultCode.TASK_SCHEDULE_INVALID, "CRON 模式需要设置 cron 表达式");
        }
        if (StringUtils.hasText(task.getCronExpr())) {
            try {
                // 使用 Spring 自身的解析器校验，保证与后续调度执行时的语义完全一致（6 段，含秒）。
                CronExpression.parse(task.getCronExpr());
            } catch (IllegalArgumentException ex) {
                throw new BusinessException(ResultCode.TASK_SCHEDULE_INVALID, "cron 表达式不合法: " + task.getCronExpr());
            }
        }
        // WEEKLY 未指定星期时默认周一，保证任务有明确的执行日。
        if ("WEEKLY".equals(task.getScheduleType()) && !StringUtils.hasText(task.getWeekDays())) {
            task.setWeekDays("1");
        }
        // weekDays 沿用现有语义：逗号分隔的 1-7（1 表示周一）。
        if (StringUtils.hasText(task.getWeekDays())) {
            for (String segment : task.getWeekDays().split(",")) {
                try {
                    int day = Integer.parseInt(segment.trim());
                    if (day < 1 || day > 7) {
                        throw new NumberFormatException("out of range");
                    }
                } catch (NumberFormatException ex) {
                    throw new BusinessException(ResultCode.TASK_SCHEDULE_INVALID, "weekDays 仅支持 1-7，逗号分隔");
                }
            }
        }
        // maxRounds 限制编排循环上限，jitterSeconds 用于错开触发高峰，二者均限制在安全区间内。
        if (task.getMaxRounds() == null || task.getMaxRounds() < 1 || task.getMaxRounds() > 50) {
            throw new BusinessException(ResultCode.TASK_SCHEDULE_INVALID, "最大轮次需在 1-50 之间");
        }
        if (task.getJitterSeconds() == null || task.getJitterSeconds() < 0 || task.getJitterSeconds() > 60) {
            throw new BusinessException(ResultCode.TASK_SCHEDULE_INVALID, "抖动需在 0-60 秒之间");
        }
    }

    private TaskVO toVO(AiTask task) {
        TaskVO vo = new TaskVO();
        BeanUtils.copyProperties(task, vo);
        return vo;
    }

    private String defaultIfBlank(String value, String defaultValue) {
        return StringUtils.hasText(value) ? value : defaultValue;
    }
}

package com.lingxi.schedule;

import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.ChatMessageRequest;
import com.lingxi.dto.ChatRequest;
import com.lingxi.entity.AiTask;
import com.lingxi.entity.AiTaskRun;
import com.lingxi.service.ModelGatewayService;
import com.lingxi.service.SystemSettingService;
import com.lingxi.service.TaskRunService;
import com.lingxi.service.impl.DevicePairService;
import com.lingxi.service.TaskToolAuthService;
import com.lingxi.vo.ChatCompletionVO;
import com.lingxi.vo.SystemSettingVO;
import com.lingxi.vo.TaskRunVO;
import com.lingxi.vo.TaskToolAuthVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 多轮任务执行器：消费 PENDING 运行记录，按轮次调用模型网关并记录调用轨迹。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaskRunExecutor {

    private static final int BATCH_SIZE = 20;
    private static final String APP = "AGENT_TASK";
    private static final int MAX_ROUNDS = 20;
    private static final int MAX_MESSAGES = 30;

    private final TaskRunService taskRunService;
    private final TaskToolAuthService taskToolAuthService;
    private final DevicePairService devicePairService;
    private final ModelGatewayService modelGatewayService;
    private final SystemSettingService systemSettingService;

    @Value("${lingxi.scheduler.run-stale-minutes:10}")
    private int staleMinutes;

    /** 供调度器轮询调用。 */
    public void executePendingRuns() {
        taskRunService.recoverStaleRuns(LocalDateTime.now().minusMinutes(Math.max(1, staleMinutes)));
        for (Long runId : taskRunService.listPendingIds(BATCH_SIZE)) {
            try {
                execute(runId);
            } catch (Exception ex) {
                log.warn("执行定时任务运行实例失败, runId={}", runId, ex);
                taskRunService.finishFailure(runId, describe(ex), 1);
            }
        }
    }

    /** 用户点击「立即运行」时同步执行一条 MANUAL 记录。 */
    public TaskRunVO runNow(Long taskId) {
        TaskRunVO run = taskRunService.createManualRun(taskId);
        try {
            execute(run.getId());
        } catch (Exception ex) {
            log.warn("手动执行定时任务失败, runId={}", run.getId(), ex);
            taskRunService.finishFailure(run.getId(), describe(ex), 1);
        }
        return taskRunService.get(run.getId());
    }

    private void execute(Long runId) {
        // 单用户并发上限：抢占前先统计该用户正在运行的实例数，达到上限则保持 PENDING，
        // 留待下一轮调度重试，避免同一用户大量任务同时占用模型网关配额。
        AiTaskRun pending = taskRunService.getEntity(runId);
        SystemSettingVO settings = systemSettingService.getRuntime();
        int maxConcurrent = settings == null || settings.getMaxConcurrent() <= 0
                ? 3 : settings.getMaxConcurrent();
        if (taskRunService.countRunningByUser(pending.getUserId()) >= maxConcurrent) {
            log.debug("单用户并发已达上限，推迟执行, runId={}, userId={}, limit={}",
                    runId, pending.getUserId(), maxConcurrent);
            return;
        }
        if (!taskRunService.claim(runId)) {
            return;
        }
        AiTaskRun run = taskRunService.getEntity(runId);
        AiTask task = taskRunService.getTask(run.getTaskId());
        if ("LOCAL_RUNNER".equals(run.getChannel())) {
            if (task.getDeviceId() == null) {
                taskRunService.finishFailure(runId, "本机任务未绑定设备", 1);
                return;
            }
            boolean dispatched = devicePairService.dispatchTask(run.getUserId(), task.getDeviceId(),
                    runId, run.getPromptFinal(), task.getModel());
            if (!dispatched) {
                taskRunService.finishFailure(runId, "本机设备不在线", 1);
                return;
            }
            taskRunService.addStep(runId, 0, "system", "已下发至本机设备 " + task.getDeviceId(),
                    "DEVICE", task.getDeviceId(), null);
            return;
        }
        int maxRounds = clampRounds(task.getMaxRounds());
        List<TaskToolAuthVO> tools = taskToolAuthService.listActiveForRun(run.getUserId(), task.getId());
        String systemPrompt = systemPrompt(tools);

        taskRunService.addStep(runId, 0, "system", systemPrompt, null, null, null);
        taskRunService.addStep(runId, 0, "user", run.getPromptFinal(), null, null, null);

        List<ChatMessageRequest> messages = new ArrayList<>();
        messages.add(message("system", systemPrompt));
        messages.add(message("user", run.getPromptFinal()));

        int currentRound = 0;
        String lastContent = "";
        try {
            for (currentRound = 1; currentRound <= maxRounds; currentRound++) {
                ChatRequest request = new ChatRequest();
                request.setModel(task.getModel());
                request.setApp(APP);
                request.setRequestId("task-run-" + runId + "-r" + currentRound);
                request.setMessages(trimMessages(messages));

                ChatCompletionVO result = modelGatewayService.completeForUser(run.getUserId(), request);
                lastContent = result.getContent() == null ? "" : result.getContent();
                taskRunService.addStep(runId, currentRound, "assistant", lastContent, null, null, null);

                TaskToolCallParser.Parsed parsed = TaskToolCallParser.parse(lastContent);
                if (parsed.getKind() == TaskToolCallParser.Kind.FINAL) {
                    taskRunService.finishSuccess(runId, parsed.getFinalContent(), currentRound);
                    return;
                }

                TaskToolAuthVO auth = findAuthorized(tools, parsed.getToolType(), parsed.getToolId());
                if (auth == null) {
                    taskRunService.addStep(runId, currentRound, "error",
                            "工具未授权: " + parsed.getToolType() + ":" + parsed.getToolId(),
                            parsed.getToolType(), parsed.getToolId(), null);
                    throw new BusinessException(ResultCode.TASK_TOOL_NOT_AUTHORIZED);
                }
                String toolResult = "已校验任务授权：" + auth.getTargetName()
                        + "；调用参数：" + parsed.getArguments();
                taskRunService.addStep(runId, currentRound, "tool", toolResult,
                        auth.getType(), auth.getTargetId(), auth.getTargetName());
                messages.add(message("assistant", lastContent));
                messages.add(message("tool", toolResult));
            }
            taskRunService.finishRoundLimit(runId, lastContent, maxRounds);
        } catch (Exception ex) {
            log.warn("多轮任务执行中断, runId={}, round={}", runId, currentRound, ex);
            taskRunService.finishFailure(runId, describe(ex), Math.max(1, currentRound));
        }
    }

    private TaskToolAuthVO findAuthorized(List<TaskToolAuthVO> tools, String type, Long targetId) {
        if (type == null || targetId == null) {
            return null;
        }
        return tools.stream()
                .filter(tool -> type.equals(tool.getType()) && targetId.equals(tool.getTargetId()))
                .findFirst()
                .orElse(null);
    }

    private String systemPrompt(List<TaskToolAuthVO> tools) {
        StringBuilder builder = new StringBuilder();
        builder.append("你是定时任务执行器。任务完成时只输出 <<FINAL>>最终答案<</FINAL>>。")
                .append("需要调用已授权工具时，只输出 <<TOOL:SKILL:123>>参数<</TOOL>> 或 <<TOOL:MCP:456>>参数<</TOOL>>。")
                .append("已授权工具：");
        if (tools.isEmpty()) {
            builder.append("无。");
        } else {
            tools.forEach(tool -> builder.append(tool.getType())
                    .append(":").append(tool.getTargetId())
                    .append("(").append(tool.getTargetName()).append(")，"));
        }
        return builder.toString();
    }

    private ChatMessageRequest message(String role, String content) {
        ChatMessageRequest message = new ChatMessageRequest();
        message.setRole(role);
        String text = content == null ? "" : content;
        message.setContent(text.length() <= 12000 ? text : text.substring(0, 12000));
        return message;
    }

    private List<ChatMessageRequest> trimMessages(List<ChatMessageRequest> messages) {
        if (messages.size() <= MAX_MESSAGES) {
            return messages;
        }
        List<ChatMessageRequest> trimmed = new ArrayList<>();
        trimmed.add(messages.get(0));
        trimmed.addAll(messages.subList(messages.size() - MAX_MESSAGES + 1, messages.size()));
        return trimmed;
    }

    private int clampRounds(Integer configured) {
        if (configured == null || configured <= 0) {
            return 3;
        }
        return Math.min(configured, MAX_ROUNDS);
    }

    private String describe(Exception ex) {
        String message = ex instanceof BusinessException ? ex.getMessage() : ex.getClass().getSimpleName();
        return message == null ? "执行失败" : message;
    }
}

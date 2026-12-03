package com.lingxi.schedule;

import com.lingxi.common.BusinessException;
import com.lingxi.dto.ChatMessageRequest;
import com.lingxi.dto.ChatRequest;
import com.lingxi.entity.AiTask;
import com.lingxi.entity.AiTaskRun;
import com.lingxi.service.ModelGatewayService;
import com.lingxi.service.TaskRunService;
import com.lingxi.vo.ChatCompletionVO;
import com.lingxi.vo.TaskRunVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collections;

/**
 * 单轮任务执行器：消费 PENDING 运行记录并调用模型网关。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaskRunExecutor {

    private static final int BATCH_SIZE = 20;
    private static final String APP = "AGENT_TASK";

    private final TaskRunService taskRunService;
    private final ModelGatewayService modelGatewayService;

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
                taskRunService.finishFailure(runId, describe(ex));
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
            taskRunService.finishFailure(run.getId(), describe(ex));
        }
        return taskRunService.get(run.getId());
    }

    private void execute(Long runId) {
        if (!taskRunService.claim(runId)) {
            return;
        }
        AiTaskRun run = taskRunService.getEntity(runId);
        if ("LOCAL_RUNNER".equals(run.getChannel())) {
            taskRunService.finishFailure(runId, "本机执行通道尚未接入");
            return;
        }
        AiTask task = taskRunService.getTask(run.getTaskId());
        ChatRequest request = new ChatRequest();
        request.setModel(task.getModel());
        request.setApp(APP);
        request.setRequestId("task-run-" + runId);
        request.setMessages(Collections.singletonList(userMessage(run.getPromptFinal())));

        ChatCompletionVO result = modelGatewayService.completeForUser(run.getUserId(), request);
        taskRunService.finishSuccess(runId, result.getContent(), 1);
    }

    private ChatMessageRequest userMessage(String prompt) {
        ChatMessageRequest message = new ChatMessageRequest();
        message.setRole("user");
        String content = prompt == null ? "" : prompt;
        message.setContent(content.length() <= 12000 ? content : content.substring(0, 12000));
        return message;
    }

    private String describe(Exception ex) {
        String message = ex instanceof BusinessException ? ex.getMessage() : ex.getClass().getSimpleName();
        return message == null ? "执行失败" : message;
    }
}

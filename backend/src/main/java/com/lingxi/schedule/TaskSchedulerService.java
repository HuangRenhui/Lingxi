package com.lingxi.schedule;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.lingxi.entity.AiTask;
import com.lingxi.entity.AiTaskRun;
import com.lingxi.mapper.AiTaskMapper;
import com.lingxi.mapper.AiTaskRunMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 定时任务调度器：只负责触发与记录运行实例，不执行模型调用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lingxi.scheduler", name = "enabled", havingValue = "true")
public class TaskSchedulerService {

    private static final int BATCH_SIZE = 50;

    private final AiTaskMapper aiTaskMapper;
    private final AiTaskRunMapper aiTaskRunMapper;
    private final PlatformTransactionManager transactionManager;

    @Scheduled(fixedDelayString = "${lingxi.scheduler.task-poll-ms:60000}",
            initialDelayString = "${lingxi.scheduler.initial-delay-ms:60000}")
    public void pollDueTasks() {
        LocalDateTime now = LocalDateTime.now();
        initializeMissingSchedules(now);
        List<AiTask> dueTasks = aiTaskMapper.selectList(new LambdaQueryWrapper<AiTask>()
                .eq(AiTask::getStatus, "ENABLED")
                .isNotNull(AiTask::getNextRunAt)
                .le(AiTask::getNextRunAt, now)
                .orderByAsc(AiTask::getNextRunAt)
                .last("LIMIT " + BATCH_SIZE));
        for (AiTask task : dueTasks) {
            try {
                // 推进 next_run_at 与落 run 记录必须在同一事务：
                // 两步之间失败会让任务被静默跳过且没有任何运行记录可追溯。
                new TransactionTemplate(transactionManager)
                        .executeWithoutResult(status -> trigger(task, now));
            } catch (Exception ex) {
                log.warn("触发定时任务失败, taskId={}", task.getId(), ex);
            }
        }
    }

    /** 新建任务没有 next_run_at，首次轮询时补一个明确的下次执行时间。 */
    private void initializeMissingSchedules(LocalDateTime now) {
        List<AiTask> tasks = aiTaskMapper.selectList(new LambdaQueryWrapper<AiTask>()
                .eq(AiTask::getStatus, "ENABLED")
                .isNull(AiTask::getNextRunAt)
                .last("LIMIT " + BATCH_SIZE));
        for (AiTask task : tasks) {
            LocalDateTime next = ScheduleCalculator.next(task, now);
            aiTaskMapper.update(null, new LambdaUpdateWrapper<AiTask>()
                    .eq(AiTask::getId, task.getId())
                    .eq(AiTask::getStatus, "ENABLED")
                    .isNull(AiTask::getNextRunAt)
                    .set(AiTask::getNextRunAt, next));
        }
    }

    private void trigger(AiTask task, LocalDateTime now) {
        LocalDateTime expected = task.getNextRunAt();
        LocalDateTime next = ScheduleCalculator.next(task, now);
        long runCount = (task.getRunCount() == null ? 0 : task.getRunCount()) + 1;
        // 把读到的 next_run_at 作为乐观锁条件，多实例轮询时只有一个请求能抢占成功
        int affected = aiTaskMapper.update(null, new LambdaUpdateWrapper<AiTask>()
                .eq(AiTask::getId, task.getId())
                .eq(AiTask::getStatus, "ENABLED")
                .eq(AiTask::getNextRunAt, expected)
                .set(AiTask::getNextRunAt, next)
                .set(AiTask::getLastRunAt, now)
                .set(AiTask::getRunCount, runCount)
                .set(AiTask::getUpdatedAt, now));
        if (affected == 0) {
            return;
        }
        AiTaskRun run = new AiTaskRun();
        run.setTaskId(task.getId());
        run.setUserId(task.getUserId());
        run.setStatus("PENDING");
        run.setChannel("LOCAL".equals(task.getRunLocation()) ? "LOCAL_RUNNER" : "CLOUD_WORKER");
        run.setRounds(0);
        run.setPromptFinal(render(task, runCount, now));
        aiTaskRunMapper.insert(run);
    }

    private String render(AiTask task, long runCount, LocalDateTime now) {
        String template = task.getPromptTemplate() == null ? "" : task.getPromptTemplate();
        String lastOutput = task.getLastOutput() == null ? "" : task.getLastOutput();
        return template.replace("{{date}}", now.toLocalDate().toString())
                .replace("{{run_count}}", String.valueOf(runCount))
                .replace("{{last_output}}", lastOutput);
    }
}

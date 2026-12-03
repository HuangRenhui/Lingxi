package com.lingxi.schedule;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时扫描待执行运行实例，与触发调度器分离，避免长调用阻塞触发轮询。
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "lingxi.scheduler", name = "enabled", havingValue = "true")
public class TaskRunScheduler {

    private final TaskRunExecutor taskRunExecutor;

    @Scheduled(fixedDelayString = "${lingxi.scheduler.run-poll-ms:30000}",
            initialDelayString = "${lingxi.scheduler.run-poll-ms:30000}")
    public void pollPendingRuns() {
        taskRunExecutor.executePendingRuns();
    }
}

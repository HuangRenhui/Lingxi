package com.lingxi.schedule;

import com.lingxi.entity.AiTask;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 定时任务提示词渲染器。
 */
@Component
public class PromptRenderer {

    /**
     * 替换模板内置占位符，缺省值按空串处理。
     */
    public String render(AiTask task, long runCount, LocalDateTime now) {
        String template = task.getPromptTemplate() == null ? "" : task.getPromptTemplate();
        String lastOutput = task.getLastOutput() == null ? "" : task.getLastOutput();
        return template.replace("{{date}}", now.toLocalDate().toString())
                .replace("{{run_count}}", String.valueOf(runCount))
                .replace("{{last_output}}", lastOutput);
    }
}

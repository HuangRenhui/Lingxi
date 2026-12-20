package com.lingxi.service;

import com.lingxi.entity.AiTask;
import com.lingxi.entity.AiTaskRun;
import com.lingxi.vo.AdminTaskRunVO;
import com.lingxi.vo.PageResult;
import com.lingxi.vo.TaskRunStepVO;
import com.lingxi.vo.TaskRunVO;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 定时任务运行实例服务。
 */
public interface TaskRunService {

    /** 当前用户的运行记录分页列表。 */
    PageResult<TaskRunVO> listMine(int page, int size, String status, String triggerType);

    /** 管理端全量运行队列分页列表。 */
    PageResult<AdminTaskRunVO> listQueue(int page, int size, String status);

    /** 管理端终止 PENDING / RUNNING 运行记录。 */
    void cancelByAdmin(Long id);

    /** 当前用户的单条运行记录。 */
    TaskRunVO get(Long id);

    /** 立即运行：创建 MANUAL 运行记录并累加任务运行次数。 */
    TaskRunVO createManualRun(Long taskId);

    /** 执行器内部读取运行实体，不做归属校验。 */
    AiTaskRun getEntity(Long id);

    /** 执行器内部读取任务实体，不做归属校验。 */
    AiTask getTask(Long id);

    /** 抢占 PENDING 运行记录，PENDING → RUNNING。 */
    boolean claim(Long runId);

    /** 执行成功回写，RUNNING → SUCCESS，并更新任务上次输出。 */
    void finishSuccess(Long runId, String summary, int rounds);

    /** 执行失败回写，RUNNING → FAILED。 */
    void finishFailure(Long runId, String error);

    /** 执行失败回写并指定已消耗轮次。 */
    void finishFailure(Long runId, String error, int rounds);

    /** 达到轮次上限回写，RUNNING → ROUND_LIMIT。 */
    void finishRoundLimit(Long runId, String summary, int rounds);

    /** 追加运行步骤，用于多轮轨迹回看。 */
    void addStep(Long runId, int roundNo, String role, String content,
                 String toolType, Long toolId, String toolName);

    /** 当前用户的运行步骤，按轮次和时间排序。 */
    List<TaskRunStepVO> listSteps(Long runId);

    /** 将超时的 RUNNING 记录收敛为 FAILED。 */
    int recoverStaleRuns(LocalDateTime threshold);

    /** 待执行运行记录 ID，按创建顺序取。 */
    List<Long> listPendingIds(int limit);

    /** 统计指定用户当前 RUNNING 的运行记录数，用于单用户并发上限控制。 */
    int countRunningByUser(Long userId);
}

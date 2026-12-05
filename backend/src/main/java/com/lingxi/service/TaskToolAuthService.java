package com.lingxi.service;

import com.lingxi.dto.TaskToolAuthRequest;
import com.lingxi.vo.TaskToolAuthVO;

import java.util.List;

/**
 * 任务可调用工具（Skill / MCP）的授权管理。
 */
public interface TaskToolAuthService {

    /** 当前用户的任务工具授权列表。 */
    List<TaskToolAuthVO> list(Long taskId);

    /** 授予任务调用工具的权限。 */
    void grant(Long taskId, TaskToolAuthRequest request);

    /** 撤销任务的工具权限。 */
    void revoke(Long taskId, String type, Long targetId);

    /** 执行期读取授权，不做登录上下文校验。 */
    List<TaskToolAuthVO> listActiveForRun(Long userId, Long taskId);
}

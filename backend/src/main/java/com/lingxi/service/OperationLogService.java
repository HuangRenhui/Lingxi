package com.lingxi.service;

import com.lingxi.entity.OperationLog;
import com.lingxi.vo.OperationLogVO;
import com.lingxi.vo.PageResult;

/**
 * 管理端操作日志服务。
 */
public interface OperationLogService {

    /** 按关键词、模块、结果、日期分页查询。 */
    PageResult<OperationLogVO> list(int page, int size, String keyword, String module, String result,
                                    String startDate, String endDate);

    /** 今日操作数、失败数、近 7 天操作人数与已覆盖模块。 */
    OperationLogVO.Stats stats();

    /** 写入一条操作日志，由管理端写请求拦截器调用。 */
    void record(OperationLog log);
}

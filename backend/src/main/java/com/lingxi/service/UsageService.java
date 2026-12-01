package com.lingxi.service;

import com.lingxi.dto.UsageQuery;
import com.lingxi.dto.UsageRecordCreateRequest;
import com.lingxi.vo.PageResult;
import com.lingxi.vo.UsageRecordVO;
import com.lingxi.vo.UsageStatsVO;

/**
 * 用量统计服务。
 */
public interface UsageService {

    /** 当前用户的用量列表 */
    PageResult<UsageRecordVO> listMine(int page, int size, UsageQuery query);

    /** 当前用户的单条用量 */
    UsageRecordVO getMine(Long id);

    /** 当前用户的用量统计 */
    UsageStatsVO statsMine(UsageQuery query);

    /** 管理端全量用量列表 */
    PageResult<UsageRecordVO> listAll(int page, int size, UsageQuery query);

    /** 管理端单条用量 */
    UsageRecordVO get(Long id);

    /** 管理端全量统计 */
    UsageStatsVO statsAll(UsageQuery query);

    /** 管理端补录 */
    UsageRecordVO create(UsageRecordCreateRequest request);

    /** 管理端逻辑删除误录记录 */
    void delete(Long id);
}

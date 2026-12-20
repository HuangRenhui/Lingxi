package com.lingxi.service;

import com.lingxi.entity.SubscriptionPlan;
import com.lingxi.vo.PageResult;
import com.lingxi.vo.SubscriptionPlanLogVO;

/**
 * 订阅套餐变更记录服务。
 */
public interface SubscriptionPlanLogService {

    /** 分页查询变更记录（仅管理员），按时间倒序。 */
    PageResult<SubscriptionPlanLogVO> list(int page, int size);

    /** 记录一次套餐更新流水。before 为更新前快照，after 为更新后快照。 */
    void record(SubscriptionPlan before, SubscriptionPlan after, String operator);
}

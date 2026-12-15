package com.lingxi.service;

import com.lingxi.vo.MonitorOverviewVO;

import java.util.List;

/**
 * 管理端实时监控聚合（只读）。
 */
public interface MonitorService {

    /** 监控概览：在线用户、队列、延迟、错误率与 24 小时趋势。 */
    MonitorOverviewVO overview();

    /** 渠道健康度：按上游渠道聚合近 24 小时调用表现。 */
    List<MonitorOverviewVO.Channel> channels();
}

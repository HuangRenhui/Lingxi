package com.lingxi.service;

import com.lingxi.dto.ApplicationSwitchSaveRequest;

import java.util.Map;

/**
 * 应用与工具开关服务。
 */
public interface ApplicationSwitchService {

    /**
     * 读取全部显式配置的开关（appKey → enabled）。
     * 表中无记录的应用由前端按默认启用处理。
     */
    Map<String, Boolean> list();

    /**
     * 按 appKey 幂等更新一个开关，仅管理员可调用。
     */
    void save(ApplicationSwitchSaveRequest request);
}

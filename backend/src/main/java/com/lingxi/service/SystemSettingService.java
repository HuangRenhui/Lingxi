package com.lingxi.service;

import com.lingxi.dto.SystemSettingSaveRequest;
import com.lingxi.vo.SystemSettingVO;

/**
 * 管理端系统设置服务。
 */
public interface SystemSettingService {

    /**
     * 读取系统设置，缺失项按默认值回填。
     */
    SystemSettingVO get();

    /**
     * 保存系统设置，按 key 幂等更新。
     */
    SystemSettingVO save(SystemSettingSaveRequest request);
}

package com.lingxi.service;

import com.lingxi.dto.SystemSettingSaveRequest;
import com.lingxi.vo.SystemSettingVO;

/**
 * 管理端系统设置服务。
 */
public interface SystemSettingService {

    /**
     * 读取系统设置，缺失项按默认值回填（仅管理员）。
     */
    SystemSettingVO get();

    /**
     * 供业务链路读取运行时策略，缺失项按默认值回填，不做管理员校验。
     *
     * <p>带短时缓存，避免每个请求都查库；保存设置后缓存失效。
     * 返回 {@code null} 仅表示查询异常，调用方应按「配置未就绪、放行」处理。</p>
     */
    SystemSettingVO getRuntime();

    /**
     * 保存系统设置，按 key 幂等更新。
     */
    SystemSettingVO save(SystemSettingSaveRequest request);
}

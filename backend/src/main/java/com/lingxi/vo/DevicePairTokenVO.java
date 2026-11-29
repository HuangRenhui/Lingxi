package com.lingxi.vo;

import lombok.Data;

/**
 * 设备配对令牌。
 */
@Data
public class DevicePairTokenVO {

    /** 设备连接 WebSocket 时使用的令牌 */
    private String token;

    /** 令牌有效期（秒） */
    private long expiresIn;
}

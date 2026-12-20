package com.lingxi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 在线会话视图对象。
 */
@Data
@Schema(description = "在线会话")
public class UserSessionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 会话唯一标识（JWT jti） */
    private String jti;

    /** 设备名称 */
    private String deviceName;

    /** 来源 IP */
    private String ip;

    /** 登录时间（秒级时间戳） */
    private long issuedAt;

    /** 过期时间（秒级时间戳） */
    private long expiresAt;

    /** 是否当前会话 */
    private boolean current;
}

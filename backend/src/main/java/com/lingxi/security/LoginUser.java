package com.lingxi.security;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 登录用户上下文对象（由 JWT 解析后放入 SecurityContext）。
 */
@Data
@NoArgsConstructor
public class LoginUser implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String username;

    private String role;

    /** 当前会话唯一标识（JWT jti）；老令牌为 null。 */
    private String jti;

    public LoginUser(Long id, String username, String role) {
        this.id = id;
        this.username = username;
        this.role = role;
    }

    public LoginUser(Long id, String username, String role, String jti) {
        this.id = id;
        this.username = username;
        this.role = role;
        this.jti = jti;
    }
}

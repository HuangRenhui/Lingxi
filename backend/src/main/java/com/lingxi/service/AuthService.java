package com.lingxi.service;

import com.lingxi.dto.LoginRequest;
import com.lingxi.dto.RegisterRequest;
import com.lingxi.vo.LoginVO;
import com.lingxi.vo.TokenRefreshVO;
import com.lingxi.vo.UserSessionVO;
import com.lingxi.vo.UserVO;

import java.util.List;

/**
 * 认证服务（B1）。
 */
public interface AuthService {

    LoginVO login(LoginRequest request);

    /**
     * 注册：校验邮箱验证码后创建账号，并按邀请码绑定邀请关系。
     */
    LoginVO register(RegisterRequest request);

    UserVO currentUser();

    /**
     * 刷新令牌：旧令牌立即失效，返回新的令牌与有效期。
     */
    TokenRefreshVO refresh(String token);

    /**
     * 注销：将当前令牌加入黑名单；令牌缺失或已过期时直接忽略。
     */
    void logout(String token);

    /** 当前登录用户的在线会话列表。 */
    List<UserSessionVO> listMySessions();

    /** 下线当前用户的一个会话；jti 不属于当前用户时不做任何操作。 */
    void deleteMySession(String jti);
}

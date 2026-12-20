package com.lingxi.service;

import com.lingxi.vo.UserSessionVO;

import java.util.List;

/**
 * 在线会话服务：基于 Redis 记录每次登录的会话，支持列表、单个下线与该用户全部下线。
 */
public interface UserSessionService {

    /** 注册一个会话；到期时间与令牌有效期一致。 */
    void register(String jti, Long userId, String deviceId, String deviceName, String ip,
                  long issuedAtSeconds, long expiresAtSeconds);

    /** 刷新时续期会话（保留原 jti 与元数据，仅延长过期时间）。 */
    void renew(String jti, long expiresAtSeconds);

    /** 列出某用户的在线会话（已过期项会被清理）。currentJti 对应的会话标记为当前。 */
    List<UserSessionVO> listByUser(Long userId, String currentJti);

    /** 会话是否仍存活（用于刷新令牌时校验会话未被下线）。 */
    boolean exists(String jti);

    /** 下线单个会话；不存在时幂等成功。 */
    void remove(String jti);

    /** 下线某用户全部会话。 */
    void removeAll(Long userId);
}

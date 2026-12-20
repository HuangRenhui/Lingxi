package com.lingxi.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lingxi.common.RedisKeys;
import com.lingxi.service.UserSessionService;
import com.lingxi.vo.UserSessionVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 在线会话实现。会话明细与用户会话索引均存 Redis，TTL 随令牌有效期；
 * Redis 故障时按「无会话」降级（不阻断登录与业务），仅记录日志。
 */
@Slf4j
@Service
public class UserSessionServiceImpl implements UserSessionService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final StringRedisTemplate redisTemplate;

    public UserSessionServiceImpl(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void register(String jti, Long userId, String deviceId, String deviceName, String ip,
                         long issuedAtSeconds, long expiresAtSeconds) {
        if (!StringUtils.hasText(jti) || userId == null) {
            return;
        }
        long ttl = expiresAtSeconds - System.currentTimeMillis() / 1000L;
        if (ttl <= 0) {
            return;
        }
        try {
            SessionMeta meta = new SessionMeta(jti, userId, deviceId, deviceName, ip,
                    issuedAtSeconds, expiresAtSeconds);
            redisTemplate.opsForValue().set(RedisKeys.authSession(jti), MAPPER.writeValueAsString(meta),
                    Duration.ofSeconds(ttl));
            redisTemplate.opsForSet().add(RedisKeys.userSessions(userId), jti);
            redisTemplate.expire(RedisKeys.userSessions(userId), Duration.ofSeconds(ttl + 60L));
        } catch (Exception ex) {
            log.warn("注册在线会话失败: jti={}, userId={}", jti, userId, ex);
        }
    }

    @Override
    public void renew(String jti, long expiresAtSeconds) {
        if (!StringUtils.hasText(jti)) {
            return;
        }
        try {
            String key = RedisKeys.authSession(jti);
            String raw = redisTemplate.opsForValue().get(key);
            if (!StringUtils.hasText(raw)) {
                return;
            }
            SessionMeta meta = MAPPER.readValue(raw, SessionMeta.class);
            meta.expiresAt = expiresAtSeconds;
            long ttl = expiresAtSeconds - System.currentTimeMillis() / 1000L;
            if (ttl <= 0) {
                return;
            }
            redisTemplate.opsForValue().set(key, MAPPER.writeValueAsString(meta), Duration.ofSeconds(ttl));
            if (meta.userId != null) {
                redisTemplate.expire(RedisKeys.userSessions(meta.userId), Duration.ofSeconds(ttl + 60L));
            }
        } catch (Exception ex) {
            log.warn("续期在线会话失败: jti={}", jti, ex);
        }
    }

    @Override
    public List<UserSessionVO> listByUser(Long userId, String currentJti) {
        if (userId == null) {
            return Collections.emptyList();
        }
        try {
            Set<String> jtis = redisTemplate.opsForSet().members(RedisKeys.userSessions(userId));
            if (jtis == null || jtis.isEmpty()) {
                return Collections.emptyList();
            }
            long now = System.currentTimeMillis() / 1000L;
            List<UserSessionVO> result = new ArrayList<>();
            for (String jti : jtis) {
                String raw = redisTemplate.opsForValue().get(RedisKeys.authSession(jti));
                if (!StringUtils.hasText(raw)) {
                    // 会话明细已过期，从索引中清理
                    redisTemplate.opsForSet().remove(RedisKeys.userSessions(userId), jti);
                    continue;
                }
                SessionMeta meta = MAPPER.readValue(raw, SessionMeta.class);
                if (meta.expiresAt <= now) {
                    redisTemplate.opsForSet().remove(RedisKeys.userSessions(userId), jti);
                    continue;
                }
                UserSessionVO vo = new UserSessionVO();
                vo.setJti(meta.jti);
                vo.setDeviceName(meta.deviceName);
                vo.setIp(meta.ip);
                vo.setIssuedAt(meta.issuedAt);
                vo.setExpiresAt(meta.expiresAt);
                vo.setCurrent(jti.equals(currentJti));
                result.add(vo);
            }
            result.sort((a, b) -> Long.compare(b.getIssuedAt(), a.getIssuedAt()));
            return result;
        } catch (Exception ex) {
            log.warn("查询在线会话失败: userId={}", userId, ex);
            return Collections.emptyList();
        }
    }

    @Override
    public boolean exists(String jti) {
        if (!StringUtils.hasText(jti)) {
            // 老令牌无 jti：按「仍存活」处理，避免刷新链路拒绝历史会话。
            return true;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.authSession(jti)));
        } catch (Exception ex) {
            log.warn("查询会话存活状态失败: jti={}", jti, ex);
            return true;
        }
    }

    @Override
    public void remove(String jti) {
        if (!StringUtils.hasText(jti)) {
            return;
        }
        try {
            String key = RedisKeys.authSession(jti);
            String raw = redisTemplate.opsForValue().get(key);
            redisTemplate.delete(key);
            if (StringUtils.hasText(raw)) {
                SessionMeta meta = MAPPER.readValue(raw, SessionMeta.class);
                if (meta.userId != null) {
                    redisTemplate.opsForSet().remove(RedisKeys.userSessions(meta.userId), jti);
                }
            }
        } catch (Exception ex) {
            log.warn("下线会话失败: jti={}", jti, ex);
        }
    }

    @Override
    public void removeAll(Long userId) {
        if (userId == null) {
            return;
        }
        try {
            String indexKey = RedisKeys.userSessions(userId);
            Set<String> jtis = redisTemplate.opsForSet().members(indexKey);
            if (jtis != null && !jtis.isEmpty()) {
                List<String> sessionKeys = new ArrayList<>();
                for (String jti : jtis) {
                    sessionKeys.add(RedisKeys.authSession(jti));
                }
                redisTemplate.delete(sessionKeys);
            }
            redisTemplate.delete(indexKey);
        } catch (Exception ex) {
            log.warn("下线用户全部会话失败: userId={}", userId, ex);
        }
    }

    /** 会话元数据（JSON 存于 Redis）。 */
    private static class SessionMeta {
        public String jti;
        public Long userId;
        public String deviceId;
        public String deviceName;
        public String ip;
        public long issuedAt;
        public long expiresAt;

        public SessionMeta() {
        }

        public SessionMeta(String jti, Long userId, String deviceId, String deviceName, String ip,
                           long issuedAt, long expiresAt) {
            this.jti = jti;
            this.userId = userId;
            this.deviceId = deviceId;
            this.deviceName = deviceName;
            this.ip = ip;
            this.issuedAt = issuedAt;
            this.expiresAt = expiresAt;
        }
    }
}

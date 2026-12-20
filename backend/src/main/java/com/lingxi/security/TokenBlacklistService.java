package com.lingxi.security;

import com.lingxi.common.RedisKeys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 已注销令牌黑名单。
 *
 * <p>黑名单仅用于让未过期的 JWT 提前失效；Redis 不可用时忽略相关操作，避免阻断登录与业务请求。</p>
 */
@Slf4j
@Component
public class TokenBlacklistService {

    /** 单实例兜底：Redis 不可用时，本机仍能拒绝凭据变更前签发的令牌。 */
    private static final long LOCAL_RETENTION_SECONDS = 7 * 24 * 60 * 60L;
    private final Map<Long, Long> localInvalidBefore = new ConcurrentHashMap<>();

    private final StringRedisTemplate redisTemplate;

    public TokenBlacklistService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 将令牌加入黑名单，TTL 为令牌剩余有效期；已过期的令牌无需写入。
     */
    public void blacklist(String token, long ttlSeconds) {
        if (!StringUtils.hasText(token) || ttlSeconds <= 0) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(RedisKeys.tokenBlacklist(token), "1", Duration.ofSeconds(ttlSeconds));
        } catch (RuntimeException ex) {
            // 不记录 token 本身，避免日志泄露凭证；用 error 级别保证监控能告警，
            // 否则「注销成功但令牌仍可用」会静默发生。
            log.error("Redis 不可用，令牌未能加入黑名单，该令牌在过期前仍然有效", ex);
        }
    }

    /**
     * 判断令牌是否已注销。
     *
     * <p>Redis 异常时放行（fail-open）：黑名单只是「提前失效」的优化，
     * 若改为 fail-closed，一次 Redis 抖动会让全站已登录用户同时被踢下线。
     * 代价是故障期间已注销的令牌会恢复可用，因此这里用 error 级别记录并依赖告警
     * 促使运维尽快恢复 Redis。生产环境已配置连接与读取超时，避免请求被长时间阻塞。</p>
     */
    public boolean isBlacklisted(String token) {
        if (!StringUtils.hasText(token)) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.tokenBlacklist(token)));
        } catch (RuntimeException ex) {
            log.error("Redis 不可用，本次跳过令牌黑名单校验（已注销令牌可能短暂可用）", ex);
            return false;
        }
    }

    /**
     * 让某用户在当前时刻之前签发的所有令牌立即失效。
     *
     * <p>用于改密、禁用、删除账号等凭据变更场景：单点注销无法枚举该用户名下的全部令牌，
     * 因此记录一个「失效时间点」，由过滤器按令牌签发时间统一拒绝。</p>
     *
     * @param ttlSeconds 失效标记保留时长，应覆盖令牌最长剩余有效期
     */
    public void invalidateUserTokens(Long userId, long ttlSeconds) {
        if (userId == null || ttlSeconds <= 0) {
            return;
        }
        long nowSeconds = System.currentTimeMillis() / 1000L;
        // 先写本机兜底，Redis 故障时同一实例上的校验仍能生效
        purgeLocalIfNeeded(nowSeconds);
        localInvalidBefore.put(userId, nowSeconds);
        try {
            redisTemplate.opsForValue().set(RedisKeys.userTokenInvalidBefore(userId),
                    String.valueOf(nowSeconds), Duration.ofSeconds(ttlSeconds));
        } catch (RuntimeException ex) {
            // 与黑名单策略保持一致：Redis 故障时不阻断业务，但必须告警
            log.error("Redis 不可用，用户 {} 的存量令牌未能立即失效", userId, ex);
        }
    }

    /**
     * 判断令牌是否签发于用户凭据变更之前。
     *
     * <p>按秒比较：JWT 的 iat 精度为秒，使用秒级时间点可避免误伤同一秒内新签发的令牌。</p>
     */
    public boolean isIssuedBeforeInvalidation(Long userId, Date issuedAt) {
        if (userId == null) {
            return false;
        }
        Long local = localInvalidBefore.get(userId);
        if (local != null && (issuedAt == null || issuedAt.getTime() / 1000L < local)) {
            return true;
        }
        try {
            String value = redisTemplate.opsForValue().get(RedisKeys.userTokenInvalidBefore(userId));
            if (!StringUtils.hasText(value)) {
                return false;
            }
            long invalidBefore = Long.parseLong(value);
            // 无签发时间的令牌无法证明自己是变更后签发的，直接拒绝
            return issuedAt == null || issuedAt.getTime() / 1000L < invalidBefore;
        } catch (RuntimeException ex) {
            log.error("Redis 不可用，本次跳过用户令牌失效校验", ex);
            return false;
        }
    }

    /** 令牌吊销校验结果。 */
    public enum TokenState {
        /** 令牌有效，或 Redis 处于降级窗口本次跳过判定。 */
        OK,
        /** 已注销，或签发于用户凭据变更之前。 */
        INVALID,
        /** Redis 不可用且无法判定，调用方应按未认证处理（fail-closed）。 */
        UNKNOWN
    }

    /** Redis 故障后的降级窗口：窗口内跳过校验，避免一次抖动把全站在线用户同时踢下线。 */
    private static final long BYPASS_WINDOW_MS = 5000L;
    private volatile long bypassUntil = 0L;

    /**
     * 一次 MGET 同时校验「令牌黑名单」与「用户凭据失效时间」，把每请求两次 Redis 往返降为一次。
     *
     * <p>异常策略：单次异常返回 {@link TokenState#UNKNOWN} 并开启 5 秒降级窗口——触发异常的
     * 那个请求按未认证处理（fail-closed），窗口内的后续请求直接跳过 Redis（保可用性）。
     * 既不会因一次抖动踢掉所有在线用户，也不会在 Redis 长期故障时无限放行已注销令牌。</p>
     */
    public TokenState check(String token, Long userId, Date issuedAt) {
        return check(token, userId, issuedAt, null);
    }

    /**
     * 一次 MGET 校验黑名单、用户失效时间点与会话存活。
     *
     * @param jti 会话唯一标识；为空（老令牌）时跳过会话校验，保证平滑上线不掉线。
     */
    public TokenState check(String token, Long userId, Date issuedAt, String jti) {
        if (!StringUtils.hasText(token)) {
            return TokenState.OK;
        }
        long now = System.currentTimeMillis();
        if (now < bypassUntil) {
            return TokenState.OK;
        }
        try {
            List<String> keys = new ArrayList<>(3);
            keys.add(RedisKeys.tokenBlacklist(token));
            int invalidIndex = -1;
            int sessionIndex = -1;
            if (userId != null) {
                invalidIndex = keys.size();
                keys.add(RedisKeys.userTokenInvalidBefore(userId));
            }
            if (StringUtils.hasText(jti)) {
                sessionIndex = keys.size();
                keys.add(RedisKeys.authSession(jti));
            }
            List<String> values = redisTemplate.opsForValue().multiGet(keys);
            bypassUntil = 0L;
            if (values != null && !values.isEmpty() && values.get(0) != null) {
                return TokenState.INVALID;
            }
            Long local = userId == null ? null : localInvalidBefore.get(userId);
            if (local != null && isIssuedBefore(issuedAt, local)) {
                return TokenState.INVALID;
            }
            if (invalidIndex >= 0 && values != null && values.size() > invalidIndex
                    && StringUtils.hasText(values.get(invalidIndex))) {
                long invalidBefore = Long.parseLong(values.get(invalidIndex).trim());
                if (isIssuedBefore(issuedAt, invalidBefore)) {
                    return TokenState.INVALID;
                }
            }
            // 会话已被下线（key 不存在）则拒绝；无 jti 的老令牌 sessionIndex=-1，跳过校验。
            if (sessionIndex >= 0 && values != null && values.size() > sessionIndex
                    && values.get(sessionIndex) == null) {
                return TokenState.INVALID;
            }
            return TokenState.OK;
        } catch (RuntimeException ex) {
            bypassUntil = now + BYPASS_WINDOW_MS;
            log.error("Redis 不可用，令牌吊销校验降级 {} 秒，本次请求按未认证处理",
                    BYPASS_WINDOW_MS / 1000, ex);
            return TokenState.UNKNOWN;
        }
    }

    /** 令牌签发时间是否早于失效时间点；无签发时间的令牌一律视为过期。 */
    private boolean isIssuedBefore(Date issuedAt, long invalidBeforeSeconds) {
        return issuedAt == null || issuedAt.getTime() / 1000L < invalidBeforeSeconds;
    }

    /**
     * 防止本机兜底数据无限增长：仅在写入时清理过期条目。
     */
    private void purgeLocalIfNeeded(long nowSeconds) {
        if (localInvalidBefore.size() < 1024) {
            return;
        }
        long expireBefore = nowSeconds - LOCAL_RETENTION_SECONDS;
        localInvalidBefore.entrySet().removeIf(entry -> entry.getValue() < expireBefore);
    }
}

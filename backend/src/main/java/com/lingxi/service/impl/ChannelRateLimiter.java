package com.lingxi.service.impl;

import com.lingxi.entity.ModelChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 模型渠道运行时限流器：把 {@code provider_channel} 已落库的 rpm / concurrency / retries
 * 接入网关调用链路。
 *
 * <p>状态为进程内内存，重启后清零；多实例部署时各实例独立计数，rate 为「每实例」上限。
 * 配置值不大于 0 表示不限制，保持未配置渠道的原有行为。配置在运行期变更时惰性重建对应渠道的窗口与信号。</p>
 */
@Slf4j
@Component
public class ChannelRateLimiter {

    private final ConcurrentMap<Long, ChannelState> states = new ConcurrentHashMap<>();

    /**
     * 尝试占用一个渠道调用名额：先校验 RPM 固定窗口，再校验并发信号。
     *
     * @return true 表示已占用，调用方必须在结束（含异常）时调用 {@link #release(Long)}
     */
    public boolean acquire(ModelChannel channel) {
        if (channel == null || channel.getId() == null) {
            return true;
        }
        long channelId = channel.getId();
        int rpm = positive(channel.getRpm());
        int concurrency = positive(channel.getConcurrency());
        ChannelState state = states.computeIfAbsent(channelId, key -> new ChannelState());
        synchronized (state) {
            if (state.rpm != rpm || state.concurrency != concurrency) {
                state.rpm = rpm;
                state.concurrency = concurrency;
                state.windowMinute = currentMinute();
                state.windowCount = 0;
                state.permits = concurrency;
            }
            long minute = currentMinute();
            if (minute != state.windowMinute) {
                state.windowMinute = minute;
                state.windowCount = 0;
            }
            if (rpm > 0 && state.windowCount >= rpm) {
                log.debug("渠道 RPM 限流, channelId={}, rpm={}", channelId, rpm);
                return false;
            }
            if (concurrency > 0 && state.permits <= 0) {
                log.debug("渠道并发限流, channelId={}, concurrency={}", channelId, concurrency);
                return false;
            }
            state.windowCount++;
            if (concurrency > 0) {
                state.permits--;
            }
            return true;
        }
    }

    /** 释放一个并发名额；重复释放不会超过配置上限。 */
    public void release(Long channelId) {
        if (channelId == null) {
            return;
        }
        ChannelState state = states.get(channelId);
        if (state == null) {
            return;
        }
        synchronized (state) {
            if (state.concurrency > 0 && state.permits < state.concurrency) {
                state.permits++;
            }
        }
    }

    /** 解析上游失败重试次数，限制在 0-5，避免配置误填导致调用风暴。 */
    public int resolveRetries(ModelChannel channel) {
        int retries = channel == null || channel.getRetries() == null ? 0 : channel.getRetries();
        return Math.max(0, Math.min(5, retries));
    }

    private static long currentMinute() {
        return System.currentTimeMillis() / 60_000L;
    }

    private static int positive(Integer value) {
        return value == null || value <= 0 ? 0 : value;
    }

    private static final class ChannelState {
        private int rpm = -1;
        private int concurrency = -1;
        private long windowMinute = -1;
        private int windowCount = 0;
        private int permits = 0;
    }
}

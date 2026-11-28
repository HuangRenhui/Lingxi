package com.lingxi.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 开启 Spring 定时调度；具体任务由 lingxi.scheduler.enabled 控制是否注册。
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}

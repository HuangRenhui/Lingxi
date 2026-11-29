package com.lingxi.config;

import com.lingxi.websocket.DeviceWebSocketHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

import java.util.List;

/**
 * WebSocket 注册配置。
 */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final DeviceWebSocketHandler deviceWebSocketHandler;

    /**
     * 允许握手的来源，默认只放行本地前端；生产通过 {@code lingxi.websocket.allowed-origins} 配置。
     * 不能用 {@code "*"}：任意站点都能携带用户 Cookie/凭证发起跨站 WebSocket 劫持（CSWSH）。
     */
    @Value("${lingxi.websocket.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}")
    private List<String> allowedOrigins;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // WebSocket 的 HandlerMapping 不受 @RestController 的 /api 前缀影响，
        // 而前端按 API base（/api）拼接握手地址，因此两个路径都注册。
        registry.addHandler(deviceWebSocketHandler, "/ws/device", "/api/ws/device")
                .setAllowedOriginPatterns(allowedOrigins.toArray(new String[0]));
    }

    /**
     * 容器级 WebSocket 限制：空闲连接 2 分钟回收、单条文本消息最多 64KB。
     * 不设空闲超时，死连接不会被清理，在线会话表只增不减。
     */
    @Bean
    public ServletServerContainerFactoryBean webSocketContainer() {
        ServletServerContainerFactoryBean container = new ServletServerContainerFactoryBean();
        container.setMaxSessionIdleTimeout(120_000L);
        container.setMaxTextMessageBufferSize(64 * 1024);
        container.setMaxBinaryMessageBufferSize(64 * 1024);
        return container;
    }
}

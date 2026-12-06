package com.lingxi.websocket;

import com.lingxi.service.impl.DevicePairService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 设备反向通道：握手时校验配对令牌，连接期间接收心跳与任务结果消息。
 */
@Component
@RequiredArgsConstructor
public class DeviceWebSocketHandler extends TextWebSocketHandler {

    private static final String TOKEN_PARAM = "token";

    private final DevicePairService pairService;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = session.getUri() == null ? null
                : UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams().getFirst(TOKEN_PARAM);
        Long deviceId = pairService.resolve(token);
        if (deviceId == null) {
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("invalid pairing token"));
            return;
        }
        pairService.bind(deviceId, session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        pairService.handleDeviceMessage(session, message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        pairService.unbind(session);
    }
}

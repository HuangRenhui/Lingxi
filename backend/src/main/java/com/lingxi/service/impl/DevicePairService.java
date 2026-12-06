package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.entity.AiTask;
import com.lingxi.entity.AiTaskRun;
import com.lingxi.entity.UserDevice;
import com.lingxi.mapper.UserDeviceMapper;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.TaskRunService;
import com.lingxi.vo.DevicePairTokenVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 设备配对与下发服务：配对令牌与在线会话仅保存在当前进程内存。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DevicePairService {

    private static final long TOKEN_TTL_MILLIS = 10 * 60 * 1000L;
    private static final String SESSION_ATTR_DEVICE_ID = "deviceId";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final UserDeviceMapper userDeviceMapper;
    private final TaskRunService taskRunService;
    private final ConcurrentHashMap<String, Pairing> pairings = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, WebSocketSession> sessions = new ConcurrentHashMap<>();

    /** 为当前用户的设备发放一次性配对令牌。 */
    public DevicePairTokenVO issue(Long deviceId) {
        UserDevice device = requireOwnedDevice(deviceId);
        String token = UUID.randomUUID().toString().replace("-", "");
        pairings.put(token, new Pairing(device.getId(), System.currentTimeMillis() + TOKEN_TTL_MILLIS));
        cleanupExpired();
        DevicePairTokenVO vo = new DevicePairTokenVO();
        vo.setToken(token);
        vo.setExpiresIn(TOKEN_TTL_MILLIS / 1000);
        return vo;
    }

    /**
     * 解析并「消费」令牌：无论校验成功与否都从内存表中移除。
     *
     * <p>配对令牌只用于一次握手，若保留到 TTL 结束，泄露后可在 10 分钟内反复握手；
     * 同时它走 URL query，极易落到 Nginx access_log 或浏览器历史里。</p>
     */
    public Long resolve(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        Pairing pairing = pairings.remove(token.trim());
        if (pairing == null || pairing.expiresAt <= System.currentTimeMillis()) {
            return null;
        }
        return pairing.deviceId;
    }

    /** 绑定设备与 WebSocket 会话，并刷新活跃时间；同一设备重连时关闭旧连接。 */
    public void bind(Long deviceId, WebSocketSession session) {
        session.getAttributes().put(SESSION_ATTR_DEVICE_ID, deviceId);
        WebSocketSession previous = sessions.put(deviceId, session);
        if (previous != null && previous != session) {
            // 旧会话既不断开也不回收会造成会话与连接双泄漏
            try {
                previous.close(CloseStatus.NORMAL.withReason("replaced by new session"));
            } catch (IOException ignored) {
                // 旧连接可能已断开，关闭失败无需处理
            }
        }
        touch(deviceId);
    }

    /** 收到设备心跳时刷新活跃时间。 */
    public void touch(WebSocketSession session) {
        Object deviceId = session.getAttributes().get(SESSION_ATTR_DEVICE_ID);
        if (deviceId instanceof Long id) {
            touch(id);
        }
    }

    /** 连接关闭时解绑，避免把已关闭的会话残留在表中。 */
    public void unbind(WebSocketSession session) {
        Object deviceId = session.getAttributes().get(SESSION_ATTR_DEVICE_ID);
        if (deviceId instanceof Long id) {
            sessions.remove(id, session);
        }
    }

    /** 从登录用户发起的下发：先校验设备归属。 */
    public boolean dispatchFromUser(Long deviceId, String message) {
        requireOwnedDevice(deviceId);
        return dispatch(deviceId, message);
    }

    /** 向在线设备发送文本；离线或发送失败返回 false。 */
    public boolean dispatch(Long deviceId, String message) {
        WebSocketSession session = sessions.get(deviceId);
        if (session == null || !session.isOpen()) {
            if (session != null) {
                sessions.remove(deviceId, session);
            }
            return false;
        }
        synchronized (session) {
            try {
                session.sendMessage(new TextMessage(message));
                return true;
            } catch (IOException ex) {
                sessions.remove(deviceId, session);
                return false;
            }
        }
    }

    /** 向指定用户绑定的在线设备下发一次任务运行。 */
    public boolean dispatchTask(Long userId, Long deviceId, Long runId, String prompt, String model) {
        UserDevice device = userDeviceMapper.selectById(deviceId);
        if (device == null || !userId.equals(device.getUserId())) {
            return false;
        }
        try {
            ObjectNode message = MAPPER.createObjectNode();
            message.put("type", "TASK");
            message.put("runId", runId);
            message.put("taskId", runId);
            message.put("prompt", prompt == null ? "" : prompt);
            message.put("model", model == null ? "" : model);
            return dispatch(deviceId, MAPPER.writeValueAsString(message));
        } catch (Exception ex) {
            log.warn("设备任务下发序列化失败, deviceId={}, runId={}", deviceId, runId, ex);
            return false;
        }
    }

    /** 处理设备上行消息：心跳刷新活跃时间，RESULT 按运行记录收敛。 */
    public void handleDeviceMessage(WebSocketSession session, String payload) {
        touch(session);
        Object attribute = session.getAttributes().get(SESSION_ATTR_DEVICE_ID);
        if (!(attribute instanceof Long deviceId) || payload == null || payload.isBlank()) {
            return;
        }
        try {
            JsonNode root = MAPPER.readTree(payload);
            if (!"RESULT".equals(root.path("type").asText())) {
                return;
            }
            long runId = root.path("runId").asLong();
            AiTaskRun run = taskRunService.getEntity(runId);
            UserDevice device = userDeviceMapper.selectById(deviceId);
            if (device == null || !device.getUserId().equals(run.getUserId())) {
                return;
            }
            AiTask task = taskRunService.getTask(run.getTaskId());
            if (!deviceId.equals(task.getDeviceId())) {
                return;
            }
            String status = root.path("status").asText("FAILED");
            int rounds = Math.max(1, root.path("rounds").asInt(1));
            String content = root.path("content").asText("");
            String error = root.path("error").asText("");
            taskRunService.addStep(runId, rounds, "tool",
                    StringUtils.hasText(content) ? content : error,
                    "DEVICE", deviceId, device.getName());
            if ("SUCCESS".equals(status)) {
                taskRunService.finishSuccess(runId, content, rounds);
            } else if ("ROUND_LIMIT".equals(status)) {
                taskRunService.finishRoundLimit(runId, content, rounds);
            } else {
                taskRunService.finishFailure(runId, StringUtils.hasText(error) ? error : "本机执行失败", rounds);
            }
        } catch (Exception ex) {
            log.warn("设备结果处理失败, deviceId={}, payload={}", deviceId, payload, ex);
        }
    }

    private void touch(Long deviceId) {
        userDeviceMapper.update(null, new LambdaUpdateWrapper<UserDevice>()
                .eq(UserDevice::getId, deviceId)
                .set(UserDevice::getLastActiveAt, LocalDateTime.now()));
    }

    private UserDevice requireOwnedDevice(Long deviceId) {
        UserDevice device = userDeviceMapper.selectById(deviceId);
        if (device == null) {
            throw new BusinessException(ResultCode.DEVICE_NOT_FOUND);
        }
        if (!SecurityUtils.getUserId().equals(device.getUserId())) {
            throw new BusinessException(ResultCode.DEVICE_NOT_OWNED);
        }
        return device;
    }

    private void cleanupExpired() {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, Pairing> entry : pairings.entrySet()) {
            if (entry.getValue().expiresAt <= now) {
                pairings.remove(entry.getKey());
            }
        }
    }

    private static final class Pairing {
        private final Long deviceId;
        private final long expiresAt;

        private Pairing(Long deviceId, long expiresAt) {
            this.deviceId = deviceId;
            this.expiresAt = expiresAt;
        }
    }
}

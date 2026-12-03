package com.lingxi.service;

import com.lingxi.dto.ChatRequest;
import com.lingxi.vo.ChatCompletionVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * B2 模型网关：渠道选择、上游转发、用量落库与积分扣减。
 */
public interface ModelGatewayService {

    /** 非流式调用，一次性返回完整回复。 */
    ChatCompletionVO complete(ChatRequest request);

    /** 流式调用，按 SSE 逐段返回回复，结束时返回用量事件。 */
    SseEmitter stream(ChatRequest request);
}

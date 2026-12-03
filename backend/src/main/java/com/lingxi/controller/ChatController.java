package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.ChatRequest;
import com.lingxi.service.ModelGatewayService;
import com.lingxi.vo.ChatCompletionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 用户端模型对话接口。
 */
@RestController
@RequestMapping("/chat")
@RequiredArgsConstructor
@Tag(name = "24. 模型网关")
public class ChatController {

    private final ModelGatewayService modelGatewayService;

    /**
     * stream=true 时返回 SSE，按 delta / usage 事件分段推送；否则返回统一响应包装的完整结果。
     */
    @PostMapping
    @Operation(summary = "模型对话")
    public Object complete(@Valid @RequestBody ChatRequest request) {
        if (Boolean.TRUE.equals(request.getStream())) {
            return modelGatewayService.stream(request);
        }
        ChatCompletionVO result = modelGatewayService.complete(request);
        return Result.success(result);
    }
}

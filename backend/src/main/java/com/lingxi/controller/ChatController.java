package com.lingxi.controller;

import com.lingxi.common.Result;
import com.lingxi.dto.ChatRequest;
import com.lingxi.service.ModelGatewayService;
import com.lingxi.vo.ChatCompletionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
     * 非流式对话，返回统一响应包装的完整结果。
     */
    @PostMapping
    @Operation(summary = "模型对话")
    public Result<ChatCompletionVO> complete(@Valid @RequestBody ChatRequest request) {
        return Result.success(modelGatewayService.complete(request));
    }

    /**
     * SSE 流式对话，按 delta / usage / done 事件分段推送。
     */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "模型对话（SSE 流式）")
    public ResponseEntity<SseEmitter> stream(@Valid @RequestBody ChatRequest request) {
        return ResponseEntity.ok(modelGatewayService.stream(request));
    }
}

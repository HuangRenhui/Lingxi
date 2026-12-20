package com.lingxi.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lingxi.common.BusinessException;
import com.lingxi.common.MoneyUtil;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.ChatMessageRequest;
import com.lingxi.dto.ChatRequest;
import com.lingxi.entity.BillingRule;
import com.lingxi.entity.ModelChannel;
import com.lingxi.entity.UsageRecord;
import com.lingxi.entity.WalletAccount;
import com.lingxi.mapper.UsageRecordMapper;
import com.lingxi.security.ChannelKeyCipher;
import com.lingxi.security.LoginUser;
import com.lingxi.security.SecurityUtils;
import com.lingxi.service.BillingRuleService;
import com.lingxi.service.ModelChannelService;
import com.lingxi.service.ModelGatewayService;
import com.lingxi.service.WalletService;
import com.lingxi.vo.ChatCompletionVO;
import com.lingxi.vo.ChatUsageVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * 模型网关实现。
 *
 * <p>上游 Key 只在 {@link #buildHttpRequest} 中于后端内存解密；无论流式还是非流式，
 * 上游返回的真实 usage 都会写入 usage_record，并按计费规则扣减用户积分。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ModelGatewayServiceImpl implements ModelGatewayService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String CHAT_SERVICE = "CHAT";
    private static final String COMPLETIONS_PATH = "/chat/completions";
    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final ModelChannelService modelChannelService;
    private final BillingRuleService billingRuleService;
    private final WalletService walletService;
    private final UsageRecordMapper usageRecordMapper;
    private final ChannelKeyCipher channelKeyCipher;
    private final ChannelRateLimiter channelRateLimiter;

    @Override
    public ChatCompletionVO complete(ChatRequest request) {
        CallContext context = prepare(request);
        // 渠道限流：RPM 或并发达上限时快速失败，不占用网关配额；
        // release 放在 finally，保证异常路径同样释放并发名额。
        if (!channelRateLimiter.acquire(context.channel)) {
            throw new BusinessException(ResultCode.MODEL_NOT_AVAILABLE);
        }
        AtomicBoolean recorded = new AtomicBoolean(false);
        long started = System.currentTimeMillis();
        try {
            String payload = buildPayload(request, context.channel.getModel(), false);
            HttpRequest httpRequest = buildHttpRequest(context.channel, payload);
            int retries = channelRateLimiter.resolveRetries(context.channel);
            HttpResponse<String> response = null;
            int status = 0;
            // 仅对「上游 HTTP 失败」与「网络异常」重试，业务异常（余额不足、幂等冲突等）立即抛出；
            // 重试期间未发生扣费与落库，最终成功才扣费一次，失败只记录一条失败用量。
            for (int attempt = 0; attempt <= retries; attempt++) {
                try {
                    response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                    status = response.statusCode();
                    if (isSuccess(status)) {
                        break;
                    }
                    log.debug("上游返回 HTTP {}, 尝试重试 {}/{}, requestId={}",
                            status, attempt, retries, context.requestId);
                } catch (IOException ex) {
                    if (attempt >= retries) {
                        log.warn("模型网关非流式调用失败: requestId={}", context.requestId, ex);
                        recordFailure(context, 502, elapsed(started), new UsageTokens(),
                                ex.getClass().getSimpleName(), recorded);
                        throw new BusinessException(ResultCode.MODEL_GATEWAY_FAILED);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new BusinessException(ResultCode.MODEL_GATEWAY_FAILED);
                }
            }
            if (response == null || !isSuccess(status)) {
                recordFailure(context, status, elapsed(started), new UsageTokens(),
                        "上游返回 HTTP " + status, recorded);
                throw new BusinessException(ResultCode.MODEL_GATEWAY_FAILED);
            }
            JsonNode root = MAPPER.readTree(response.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            UsageTokens tokens = extractUsage(root);
            Amounts amounts = calculateAmounts(context, request.getModel(), tokens);

            WalletAccount account = walletService.debit(context.userId, amounts.charge, "CONSUME",
                    "模型对话 · " + request.getModel(), "chat:" + context.requestId);
            insertUsage(context, status, elapsed(started), tokens, amounts,
                    account.getBalance(), null, recorded);

            ChatCompletionVO result = new ChatCompletionVO();
            result.setRequestId(context.requestId);
            result.setModel(request.getModel());
            result.setChannelId(context.channel.getId());
            result.setContent(content);
            result.setUsage(toVO(tokens));
            result.setChargeCredits(amounts.charge);
            result.setBalance(account.getBalance());
            result.setDurationMs(elapsed(started));
            return result;
        } catch (BusinessException ex) {
            recordFailure(context, ex.getCode(), elapsed(started),
                    new UsageTokens(), ex.getMessage(), recorded);
            throw ex;
        } catch (Exception ex) {
            log.warn("模型网关非流式调用失败: requestId={}", context.requestId, ex);
            recordFailure(context, 502, elapsed(started), new UsageTokens(),
                    ex.getClass().getSimpleName(), recorded);
            throw new BusinessException(ResultCode.MODEL_GATEWAY_FAILED);
        } finally {
            channelRateLimiter.release(context.channel == null ? null : context.channel.getId());
        }
    }

    @Override
    public ChatCompletionVO completeForUser(Long userId, ChatRequest request) {
        SecurityContext previous = SecurityContextHolder.getContext();
        try {
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(new UsernamePasswordAuthenticationToken(
                    new LoginUser(userId, null, "USER"), null, Collections.emptyList()));
            SecurityContextHolder.setContext(context);
            return complete(request);
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    @Override
    public SseEmitter stream(ChatRequest request) {
        CallContext context = prepare(request);
        // 流式同样受限流约束；名额在 whenComplete 结束时释放（覆盖成功、失败、断开各路径）。
        // 流式不做上游重试：一旦推送 delta 后重试会向客户端重复吐字，语义不安全；重试仅在非流式链路生效。
        if (!channelRateLimiter.acquire(context.channel)) {
            throw new BusinessException(ResultCode.MODEL_NOT_AVAILABLE);
        }
        SseEmitter emitter = new SseEmitter(Duration.ofMinutes(5).toMillis());
        AtomicBoolean recorded = new AtomicBoolean(false);
        AtomicReference<UsageTokens> tokensRef = new AtomicReference<>(new UsageTokens());
        AtomicReference<CompletableFuture<?>> upstreamRef = new AtomicReference<>();
        StringBuilder content = new StringBuilder();
        long started = System.currentTimeMillis();

        Runnable cancelUpstream = () -> {
            CompletableFuture<?> future = upstreamRef.get();
            if (future != null) {
                future.cancel(true);
            }
        };
        emitter.onCompletion(cancelUpstream);
        emitter.onError(ex -> cancelUpstream.run());
        emitter.onTimeout(() -> {
            cancelUpstream.run();
            try {
                emitter.complete();
            } catch (IllegalStateException ignored) {
                // 已结束的 emitter 无需重复收尾
            }
        });

        try {
            String payload = buildPayload(request, context.channel.getModel(), true);
            HttpRequest httpRequest = buildHttpRequest(context.channel, payload);
            CompletableFuture<?> upstream = httpClient.sendAsync(httpRequest, HttpResponse.BodyHandlers.ofLines())
                    .whenComplete((response, error) -> {
                        try {
                            if (error != null) {
                                throw new IllegalStateException("上游连接失败", error);
                            }
                            int status = response.statusCode();
                            if (!isSuccess(status)) {
                                String detail;
                                try (var lines = response.body()) {
                                    detail = lines.limit(20).collect(Collectors.joining(" "));
                                }
                                recordFailure(context, status, elapsed(started), new UsageTokens(),
                                        "上游返回 HTTP " + status + " " + truncate(detail, 120), recorded);
                                completeWithError(emitter, ResultCode.MODEL_GATEWAY_FAILED);
                                return;
                            }
                            try (var lines = response.body()) {
                                lines.forEach(line -> {
                                    if (!line.startsWith("data:")) {
                                        return;
                                    }
                                    String data = line.substring(5).trim();
                                    if (data.isEmpty() || "[DONE]".equals(data)) {
                                        return;
                                    }
                                    try {
                                        JsonNode chunk = MAPPER.readTree(data);
                                        JsonNode delta = chunk.path("choices").path(0).path("delta").path("content");
                                        if (delta.isTextual()) {
                                            content.append(delta.asText());
                                            if (!sendDelta(emitter, delta.asText())) {
                                                cancelUpstream.run();
                                                throw new IllegalStateException("流式客户端已断开");
                                            }
                                        }
                                        JsonNode usage = chunk.path("usage");
                                        if (!usage.isMissingNode() && !usage.isNull()) {
                                            tokensRef.set(extractUsage(chunk));
                                        }
                                    } catch (IOException ex) {
                                        throw new IllegalStateException("解析上游流式响应失败", ex);
                                    }
                                });
                            }

                            UsageTokens tokens = tokensRef.get();
                            Amounts amounts = calculateAmounts(context, request.getModel(), tokens);
                            WalletAccount account = walletService.debit(context.userId, amounts.charge,
                                    "CONSUME", "模型对话 · " + request.getModel(), "chat:" + context.requestId);
                            insertUsage(context, status, elapsed(started), tokens, amounts,
                                    account.getBalance(), null, recorded);

                            Map<String, Object> event = new HashMap<>();
                            event.put("requestId", context.requestId);
                            event.put("model", request.getModel());
                            event.put("content", content.toString());
                            event.put("usage", toVO(tokens));
                            event.put("chargeCredits", amounts.charge);
                            event.put("balance", account.getBalance());
                            emitter.send(SseEmitter.event().name("usage").data(event));
                            emitter.send(SseEmitter.event().name("done").data("[DONE]"));
                            emitter.complete();
                        } catch (Exception ex) {
                            log.warn("模型网关流式调用失败: requestId={}", context.requestId, ex);
                            recordFailure(context, 502, elapsed(started), tokensRef.get(),
                                    ex.getClass().getSimpleName(), recorded);
                            if (ex instanceof BusinessException businessException) {
                                completeWithError(emitter, businessException);
                            } else {
                                completeWithError(emitter, ResultCode.MODEL_GATEWAY_FAILED);
                            }
                        } finally {
                            // 覆盖成功、上游失败与 HTTP 失败提前 return 的全部路径，避免并发名额泄漏。
                            channelRateLimiter.release(context.channel == null ? null : context.channel.getId());
                        }
                    });
            upstreamRef.set(upstream);
        } catch (BusinessException ex) {
            channelRateLimiter.release(context.channel == null ? null : context.channel.getId());
            recordFailure(context, ex.getCode(), elapsed(started), new UsageTokens(), ex.getMessage(), recorded);
            throw ex;
        } catch (Exception ex) {
            channelRateLimiter.release(context.channel == null ? null : context.channel.getId());
            log.warn("模型网关流式调用启动失败: requestId={}", context.requestId, ex);
            recordFailure(context, 502, elapsed(started), new UsageTokens(),
                    ex.getClass().getSimpleName(), recorded);
            throw new BusinessException(ResultCode.MODEL_GATEWAY_FAILED);
        }
        return emitter;
    }

    /**
     * 调用前统一完成：登录用户、幂等键、渠道选择与余额校验。
     */
    private CallContext prepare(ChatRequest request) {
        Long userId = SecurityUtils.getUserId();
        String requestId = StringUtils.hasText(request.getRequestId())
                ? request.getRequestId().trim()
                : UUID.randomUUID().toString().replace("-", "");
        Long exists = usageRecordMapper.selectCount(new LambdaQueryWrapper<UsageRecord>()
                .eq(UsageRecord::getRequestId, requestId));
        if (exists != null && exists > 0) {
            throw new BusinessException(ResultCode.DATA_CONFLICT);
        }
        ModelChannel channel = modelChannelService.resolveChannel(request.getModel());
        WalletAccount account = walletService.ensureAccount(userId);
        if (account == null || account.getBalance() == null
                || account.getBalance().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ResultCode.INSUFFICIENT_BALANCE);
        }
        String target = StringUtils.hasText(request.getApp()) ? request.getApp().trim() : CHAT_SERVICE;
        return new CallContext(userId, requestId, target, request.getModel().trim(), channel);
    }

    private String buildPayload(ChatRequest request, String upstreamModel, boolean stream) {
        try {
            ObjectNode body = MAPPER.createObjectNode();
            body.put("model", upstreamModel);
            body.put("stream", stream);
            if (stream) {
                // 上游必须在最后一块返回 usage，否则流式调用无法按真实 tokens 结算。
                body.putObject("stream_options").put("include_usage", true);
            }
            ArrayNode messages = body.putArray("messages");
            for (ChatMessageRequest message : request.getMessages()) {
                ObjectNode item = messages.addObject();
                item.put("role", message.getRole().trim());
                item.put("content", message.getContent());
            }
            if (request.getTemperature() != null) {
                body.put("temperature", request.getTemperature());
            }
            if (request.getMaxTokens() != null) {
                body.put("max_tokens", request.getMaxTokens());
            }
            return MAPPER.writeValueAsString(body);
        } catch (IOException ex) {
            throw new BusinessException(ResultCode.MODEL_GATEWAY_FAILED);
        }
    }

    private HttpRequest buildHttpRequest(ModelChannel channel, String payload) {
        URI uri;
        try {
            uri = URI.create(channel.getBaseUrl() + COMPLETIONS_PATH);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ResultCode.MODEL_GATEWAY_FAILED);
        }
        if (uri.getScheme() == null
                || !(uri.getScheme().equalsIgnoreCase("http") || uri.getScheme().equalsIgnoreCase("https"))) {
            throw new BusinessException(ResultCode.MODEL_GATEWAY_FAILED);
        }
        int timeout = channel.getTimeoutSeconds() == null ? 60 : channel.getTimeoutSeconds();
        String plainKey = channelKeyCipher.decrypt(channel.getApiKeyEncrypted());
        return HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(timeout))
                .header("Authorization", "Bearer " + plainKey)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();
    }

    private boolean isSuccess(int status) {
        return status >= 200 && status < 300;
    }

    private UsageTokens extractUsage(JsonNode root) {
        JsonNode usage = root.path("usage");
        UsageTokens tokens = new UsageTokens();
        tokens.promptTokens = nonNegative(usage.path("prompt_tokens").asInt(0));
        tokens.completionTokens = nonNegative(usage.path("completion_tokens").asInt(0));
        tokens.cachedTokens = nonNegative(usage.path("prompt_tokens_details").path("cached_tokens").asInt(0));
        tokens.cachedTokens = Math.min(tokens.cachedTokens, tokens.promptTokens);
        tokens.totalTokens = usage.hasNonNull("total_tokens")
                ? nonNegative(usage.path("total_tokens").asInt(0))
                : tokens.promptTokens + tokens.completionTokens;
        return tokens;
    }

    private Amounts calculateAmounts(CallContext context, String requestModel, UsageTokens tokens) {
        BillingRule rule = billingRuleService.findActiveRule(context.target, requestModel);
        if (rule == null) {
            return new Amounts(BigDecimal.ZERO.setScale(MoneyUtil.SCALE, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(MoneyUtil.SCALE, RoundingMode.HALF_UP));
        }
        BigDecimal priceIn = nvl(rule.getPriceIn());
        BigDecimal priceOut = nvl(rule.getPriceOut());
        BigDecimal priceCached = nvl(rule.getPriceCachedIn());
        BigDecimal costIn = nvl(rule.getCostIn());
        BigDecimal costOut = nvl(rule.getCostOut());
        BigDecimal multiplier = rule.getMultiplier() == null ? BigDecimal.ONE : rule.getMultiplier();

        int cached = tokens.cachedTokens;
        int uncached = tokens.promptTokens - cached;
        BigDecimal charge = uncachedTokenValue(uncached).multiply(priceIn)
                .add(uncachedTokenValue(cached).multiply(priceCached))
                .add(uncachedTokenValue(tokens.completionTokens).multiply(priceOut))
                .divide(THOUSAND, MoneyUtil.SCALE, RoundingMode.HALF_UP)
                .multiply(multiplier);
        BigDecimal cost = uncachedTokenValue(tokens.promptTokens).multiply(costIn)
                .add(uncachedTokenValue(tokens.completionTokens).multiply(costOut))
                .divide(THOUSAND, MoneyUtil.SCALE, RoundingMode.HALF_UP);
        return new Amounts(MoneyUtil.normalize(cost), MoneyUtil.normalize(charge));
    }

    private void insertUsage(CallContext context, int status, int durationMs, UsageTokens tokens,
                             Amounts amounts, BigDecimal balanceAfter, String errorMessage,
                             AtomicBoolean recorded) {
        UsageRecord record = new UsageRecord();
        record.setUserId(context.userId);
        record.setRequestId(context.requestId);
        record.setService(CHAT_SERVICE);
        record.setOperation(truncate(context.target + "/chat/completions", 64));
        record.setModel(context.model);
        record.setStatusCode(status);
        record.setDurationMs(durationMs);
        record.setInputTokens(tokens.promptTokens);
        record.setOutputTokens(tokens.completionTokens);
        record.setCachedTokens(tokens.cachedTokens);
        record.setUnitCount(BigDecimal.ZERO);
        record.setCostAmount(amounts.cost);
        record.setChargeCredits(amounts.charge);
        record.setBalanceAfter(balanceAfter == null ? BigDecimal.ZERO : balanceAfter);
        record.setChannelId(context.channel.getId());
        record.setErrorMessage(errorMessage == null ? null : truncate(errorMessage, 255));
        usageRecordMapper.insert(record);
        recorded.set(true);
    }

    private void recordFailure(CallContext context, int status, int durationMs, UsageTokens tokens,
                               String message, AtomicBoolean recorded) {
        if (context == null || !recorded.compareAndSet(false, true)) {
            return;
        }
        try {
            UsageRecord record = new UsageRecord();
            record.setUserId(context.userId);
            record.setRequestId(context.requestId);
            record.setService(CHAT_SERVICE);
            record.setOperation("chat/completions");
            record.setModel(context.model);
            record.setStatusCode(status);
            record.setDurationMs(durationMs);
            record.setInputTokens(tokens == null ? 0 : tokens.promptTokens);
            record.setOutputTokens(tokens == null ? 0 : tokens.completionTokens);
            record.setCachedTokens(tokens == null ? 0 : tokens.cachedTokens);
            record.setUnitCount(BigDecimal.ZERO);
            record.setCostAmount(BigDecimal.ZERO);
            record.setChargeCredits(BigDecimal.ZERO);
            record.setBalanceAfter(BigDecimal.ZERO);
            record.setChannelId(context.channel == null ? null : context.channel.getId());
            record.setErrorMessage(truncate(message, 255));
            usageRecordMapper.insert(record);
        } catch (Exception ex) {
            log.warn("模型调用失败记录落库失败: requestId={}", context.requestId, ex);
        }
    }

    private boolean sendDelta(SseEmitter emitter, String delta) {
        Map<String, Object> data = new HashMap<>();
        data.put("delta", delta);
        try {
            emitter.send(SseEmitter.event().name("delta").data(data));
            return true;
        } catch (IOException ex) {
            log.debug("流式客户端已断开，取消上游读取");
            return false;
        }
    }

    private void completeWithError(SseEmitter emitter, ResultCode resultCode) {
        completeWithError(emitter, new BusinessException(resultCode));
    }

    private void completeWithError(SseEmitter emitter, RuntimeException error) {
        try {
            emitter.completeWithError(error);
        } catch (IllegalStateException ex) {
            log.debug("流式客户端已断开，跳过错误事件");
        }
    }

    private int elapsed(long started) {
        return (int) Math.min(Integer.MAX_VALUE, System.currentTimeMillis() - started);
    }

    private int nonNegative(int value) {
        return Math.max(0, value);
    }

    private BigDecimal uncachedTokenValue(int tokens) {
        return BigDecimal.valueOf(Math.max(0, tokens));
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String normalized = value.replaceAll("[\\r\\n]+", " ").trim();
        return normalized.length() <= max ? normalized : normalized.substring(0, max);
    }

    private ChatUsageVO toVO(UsageTokens tokens) {
        ChatUsageVO vo = new ChatUsageVO();
        vo.setPromptTokens(tokens.promptTokens);
        vo.setCompletionTokens(tokens.completionTokens);
        vo.setTotalTokens(tokens.totalTokens);
        vo.setCachedTokens(tokens.cachedTokens);
        return vo;
    }

    private static final class CallContext {
        private final Long userId;
        private final String requestId;
        private final String target;
        private final String model;
        private final ModelChannel channel;

        private CallContext(Long userId, String requestId, String target, String model, ModelChannel channel) {
            this.userId = userId;
            this.requestId = requestId;
            this.target = target;
            this.model = model;
            this.channel = channel;
        }
    }

    private static final class UsageTokens {
        private int promptTokens;
        private int completionTokens;
        private int totalTokens;
        private int cachedTokens;
    }

    private static final class Amounts {
        private final BigDecimal cost;
        private final BigDecimal charge;

        private Amounts(BigDecimal cost, BigDecimal charge) {
            this.cost = cost;
            this.charge = charge;
        }
    }
}

package com.lingxi.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lingxi.common.BusinessException;
import com.lingxi.common.RedisKeys;
import com.lingxi.common.Result;
import com.lingxi.common.ResultCode;
import com.lingxi.dto.PaymentCallbackRequest;
import com.lingxi.service.PaymentCallbackService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;

/**
 * 支付渠道回调接口：签名校验通过后才处理订单与钱包。
 */
@Slf4j
@RestController
@RequestMapping("/pay")
@RequiredArgsConstructor
@Tag(name = "27. 支付回调")
public class PaymentCallbackController {

    /** 时间戳允许的偏移（秒）：超出即视为重放或渠道与平台时钟严重不一致。 */
    private static final long TIMESTAMP_TOLERANCE_SECONDS = 300L;
    /** nonce 去重保留时长（秒），需覆盖渠道的最大重试窗口。 */
    private static final long NONCE_TTL_SECONDS = 600L;

    private final PaymentCallbackService paymentCallbackService;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;

    @Value("${lingxi.payment.callback-secret:}")
    private String callbackSecret;

    @PostMapping("/callback")
    @Operation(summary = "支付/退款回调（HMAC-SHA256 验签）")
    public Result<Void> callback(@RequestBody String rawBody,
                                 @RequestHeader(value = "X-Payment-Signature", required = false) String signature) {
        if (!StringUtils.hasText(callbackSecret)) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "未配置支付回调密钥，已拒绝回调");
        }
        if (!StringUtils.hasText(signature)) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "缺少回调签名");
        }
        String expected = hmacSha256Hex(rawBody == null ? "" : rawBody, callbackSecret);
        String actual = signature.trim().toLowerCase(Locale.ROOT);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "回调签名校验失败");
        }
        PaymentCallbackRequest request;
        try {
            request = objectMapper.readValue(rawBody, PaymentCallbackRequest.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ResultCode.REQUEST_BODY_ERROR.getCode(), "回调请求体不是合法 JSON");
        }
        assertNotReplayed(request);
        paymentCallbackService.handle(request);
        // 业务成功后才占用 nonce：否则一次失败的请求会让渠道的合法重试被判成重放
        rememberNonce(request.getNonce());
        return Result.success();
    }

    /**
     * 防重放校验。
     *
     * <p>签名只覆盖 body，因此「签名合法但被原样重放」无法靠验签发现：
     * 渠道若在 body 内提供 {@code timestamp}/{@code nonce}（同样受签名保护），
     * 这里做时间窗 + 一次性校验；未提供时保持向后兼容，依赖订单状态机幂等。</p>
     */
    private void assertNotReplayed(PaymentCallbackRequest request) {
        if (request.getTimestamp() != null) {
            long now = System.currentTimeMillis() / 1000L;
            if (Math.abs(now - request.getTimestamp()) > TIMESTAMP_TOLERANCE_SECONDS) {
                throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "回调时间戳超出允许范围");
            }
        }
        if (!StringUtils.hasText(request.getNonce())) {
            return;
        }
        try {
            if (Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.payCallbackNonce(request.getNonce().trim())))) {
                throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "回调重复提交");
            }
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            // Redis 不可用时不能阻断回调（渠道会无限重试），退回订单状态机幂等并告警
            log.warn("Redis 不可用，本次跳过回调 nonce 去重", ex);
        }
    }

    private void rememberNonce(String nonce) {
        if (!StringUtils.hasText(nonce)) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(RedisKeys.payCallbackNonce(nonce.trim()), "1",
                    Duration.ofSeconds(NONCE_TTL_SECONDS));
        } catch (RuntimeException ex) {
            log.warn("Redis 不可用，回调 nonce 未能记录，重放保护降级为订单状态机", ex);
        }
    }

    private String hmacSha256Hex(String body, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "回调签名计算失败");
        }
    }
}

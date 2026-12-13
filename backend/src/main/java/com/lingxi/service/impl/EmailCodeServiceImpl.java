package com.lingxi.service.impl;

import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.service.EmailCodeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存邮箱验证码实现。重启后验证码失效，单实例内有效。
 */
@Slf4j
@Service
public class EmailCodeServiceImpl implements EmailCodeService {

    private static final long TTL_MS = 5L * 60 * 1000;
    private static final int MAX_ATTEMPTS = 5;

    private final SecureRandom random = new SecureRandom();
    private final Map<String, CodeRecord> codes = new ConcurrentHashMap<>();

    @Value("${lingxi.referral.expose-code:false}")
    private boolean exposeCode;

    @Override
    public String generate(String email) {
        String key = normalize(email);
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        codes.put(key, new CodeRecord(code, System.currentTimeMillis() + TTL_MS));
        codes.entrySet().removeIf(entry -> entry.getValue().expired());
        log.info("注册验证码已生成: email={}, expose={}", key, exposeCode);
        return exposeCode ? code : null;
    }

    @Override
    public void verify(String email, String code) {
        String key = normalize(email);
        CodeRecord record = codes.get(key);
        if (record == null || !StringUtils.hasText(code)) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "验证码不正确");
        }
        if (record.expired()) {
            codes.remove(key);
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "验证码已过期，请重新获取");
        }
        if (!record.code.equals(code.trim())) {
            record.attempts++;
            if (record.attempts >= MAX_ATTEMPTS) {
                codes.remove(key);
            }
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "验证码不正确");
        }
        codes.remove(key);
    }

    private String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static class CodeRecord {
        private final String code;
        private final long expiresAt;
        private int attempts;

        private CodeRecord(String code, long expiresAt) {
            this.code = code;
            this.expiresAt = expiresAt;
        }

        private boolean expired() {
            return System.currentTimeMillis() > expiresAt;
        }
    }
}

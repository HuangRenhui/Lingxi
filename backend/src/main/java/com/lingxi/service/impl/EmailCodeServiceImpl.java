package com.lingxi.service.impl;

import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import com.lingxi.service.EmailCodeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存邮箱验证码实现。验证码保存在进程内存，重启后失效、单实例内有效。
 *
 * <p>配置 SMTP 后生成时异步程度内地发送邮件；未配置或发送失败时仅记录日志、不阻断注册演示链路，
 * 开发环境可通过 expose-code 回传明文便于联调。</p>
 */
@Slf4j
@Service
public class EmailCodeServiceImpl implements EmailCodeService {

    private static final long TTL_MS = 5L * 60 * 1000;
    private static final int MAX_ATTEMPTS = 5;

    private final SecureRandom random = new SecureRandom();
    private final Map<String, CodeRecord> codes = new ConcurrentHashMap<>();
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${lingxi.referral.expose-code:false}")
    private boolean exposeCode;

    @Value("${lingxi.email.from:}")
    private String from;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    public EmailCodeServiceImpl(ObjectProvider<JavaMailSender> mailSenderProvider) {
        this.mailSenderProvider = mailSenderProvider;
    }

    @Override
    public String generate(String email) {
        String key = normalize(email);
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        codes.put(key, new CodeRecord(code, System.currentTimeMillis() + TTL_MS));
        codes.entrySet().removeIf(entry -> entry.getValue().expired());
        sendCode(key, code);
        log.info("注册验证码已生成: email={}, expose={}", key, exposeCode);
        return exposeCode ? code : null;
    }

    /** 有可用 SMTP 配置时发送验证码邮件；失败只记日志，避免邮件故障阻断验证码生成。 */
    private void sendCode(String email, String code) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null || !StringUtils.hasText(mailUsername)) {
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(StringUtils.hasText(from) ? from : mailUsername);
            message.setTo(email);
            message.setSubject("灵犀注册验证码");
            message.setText("您的注册验证码是 " + code + "，5 分钟内有效，请勿转发。");
            sender.send(message);
        } catch (Exception ex) {
            log.warn("注册验证码邮件发送失败: email={}, reason={}", email, ex.getMessage());
        }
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

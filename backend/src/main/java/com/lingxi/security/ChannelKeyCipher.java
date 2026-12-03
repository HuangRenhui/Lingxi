package com.lingxi.security;

import com.lingxi.common.BusinessException;
import com.lingxi.common.ResultCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 上游渠道 Key 的对称加密组件。
 *
 * <p>使用 AES-GCM 并每次生成随机 IV。主密钥由 JWT 密钥派生，
 * 避免再引入一份需要单独轮换的长期口令；更换 JWT 密钥后需重新录入渠道 Key。</p>
 */
@Component
public class ChannelKeyCipher {

    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public ChannelKeyCipher(@Value("${lingxi.jwt.secret:}") String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT 密钥未配置或长度不足 32 字节，无法加密模型渠道 Key");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8));
            this.key = new SecretKeySpec(digest, "AES");
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("初始化模型渠道密钥失败", ex);
        }
    }

    /**
     * 加密为 {@code Base64(iv).Base64(ciphertext)}，仅 stored 形式落库。
     */
    public String encrypt(String plain) {
        if (plain == null || plain.isBlank()) {
            throw new BusinessException(ResultCode.PARAM_ERROR);
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(iv) + "."
                    + Base64.getEncoder().encodeToString(encrypted);
        } catch (GeneralSecurityException ex) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR);
        }
    }

    /**
     * 解密落库密文。格式被篡改时按系统错误返回，不回显原始内容。
     */
    public String decrypt(String stored) {
        if (stored == null || stored.isBlank()) {
            throw new BusinessException(ResultCode.MODEL_GATEWAY_FAILED);
        }
        int separator = stored.indexOf('.');
        if (separator <= 0 || separator >= stored.length() - 1) {
            throw new BusinessException(ResultCode.MODEL_GATEWAY_FAILED);
        }
        try {
            byte[] iv = Base64.getDecoder().decode(stored.substring(0, separator));
            byte[] encrypted = Base64.getDecoder().decode(stored.substring(separator + 1));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new BusinessException(ResultCode.MODEL_GATEWAY_FAILED);
        }
    }

    /**
     * 仅用于列表展示的掩码，不参与加解密。
     */
    public String preview(String plain) {
        if (plain == null || plain.length() <= 8) {
            return "****";
        }
        return plain.substring(0, 4) + "****" + plain.substring(plain.length() - 4);
    }
}

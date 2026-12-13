package com.lingxi.service;

/**
 * 注册邮箱验证码服务。
 *
 * <p>验证码保存在进程内存中，5 分钟有效；校验失败 5 次后作废。
 * 生产环境不回传明文验证码，需接入邮件发送后再开放自助注册。</p>
 */
public interface EmailCodeService {

    /**
     * 生成并保存验证码。
     *
     * @return 开发环境返回明文验证码供联调，其余环境返回 {@code null}
     */
    String generate(String email);

    /**
     * 校验并消费验证码，失败抛业务异常。
     */
    void verify(String email, String code);
}

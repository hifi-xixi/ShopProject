package com.ecommerce.dto;

import lombok.Data;

/**
 * 忘记密码（找回密码）请求体
 *
 * <pre>
 * POST /shop/user/forgotPassword
 * { "email": "zhangsan@163.com", "code": "123456", "newPass": "654321" }
 * </pre>
 *
 * <p>无需登录：校验邮箱 + 邮箱验证码通过后，直接重置密码。</p>
 */
@Data
public class ForgotPasswordDto {

    /** 注册时绑定的邮箱 */
    private String email;

    /** 邮箱里收到的 6 位验证码 */
    private String code;

    /** 新密码（明文，长度至少 6 位） */
    private String newPass;
}

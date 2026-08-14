package com.ecommerce.dto;

import lombok.Data;

/**
 * 修改密码请求体
 *
 * <pre>
 * POST /shop/user/changePassword
 * { "oldPass": "123456", "mailCode": "654321", "newPass": "654321" }
 * </pre>
 *
 * <p>两种凭证二选一：oldPass（原密码）或 mailCode（发送到邮箱的验证码），
 * 至少传一个，后端通过其一即允许改密。</p>
 */
@Data
public class ChangePasswordDto {

    /** 原密码（前端传来的明文，后端用 MD5 比对）。忘记原密码时可不传 */
    private String oldPass;

    /** 邮箱验证码（已登录后发到自己邮箱的 6 位码）。用邮箱验证时传 */
    private String mailCode;

    /** 新密码（明文，长度至少 6 位） */
    private String newPass;
}

package com.ecommerce.dto;

import lombok.Data;

/**
 * 更新个人信息请求体（个人中心）
 *
 * <pre>
 * PUT /shop/user/updateInfo
 * { "phone": "13900000000", "sex": "女", "photo": "avatar/1690000000000-1.jpg" }
 * </pre>
 *
 * <p>三个字段都可选，前端只传要改的字段，后端只更新非空字段。</p>
 */
@Data
public class UpdateInfoDto {

    /** 手机号（可选） */
    private String phone;

    /** 性别（可选） */
    private String sex;

    /** 头像在七牛上的 key（可选） */
    private String photo;
}

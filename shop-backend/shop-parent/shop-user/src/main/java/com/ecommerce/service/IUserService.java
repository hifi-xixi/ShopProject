package com.ecommerce.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ecommerce.dto.UpdateInfoDto;
import com.ecommerce.entity.User;

import java.util.Map;

public interface IUserService extends IService<User> {

    /**
     * 发送邮箱验证码（前置：图形验证码校验通过）
     *
     * @param mail 目标邮箱
     * @param key  图形验证码的 key（前端刷新时随机生成，与邮箱无关）
     * @param code 图形验证码
     */
    void sendMailCode(String mail, String key, String code);

    /**
     * 注册：校验邮箱验证码、用户名/邮箱/手机号唯一，密码 MD5 后入库
     *
     * @param user     注册信息（upass 为明文，方法内部加密）
     * @param mailCode 邮箱收到的验证码
     * @return 提示信息
     */
    String register(User user, String mailCode);

    /**
     * 登录：校验用户名密码，成功返回 {accessToken, refreshToken, user}，失败返回 null
     */
    Map<String, Object> login(String uname, String upass);

    /**
     * 用 refreshToken 换新的一组 token（旋转：旧 token 作废），无效返回 null
     */
    Map<String, Object> refresh(String refreshToken);

    /**
     * 退出：删除 redis 里对应的 refreshToken
     */
    void logout(String refreshToken);

    /**
     * 修改密码（已登录）：原密码 或 邮箱验证码 二选一通过即可
     * → 更新新密码（MD5）→ 让该用户所有 refresh token 失效
     *
     * @param uid      当前登录用户 id（网关注入的 userId）
     * @param oldPass  原密码明文（可空，与 mailCode 二选一）
     * @param newPass  新密码明文
     * @param mailCode 邮箱验证码（可空，与 oldPass 二选一）
     */
    void changePassword(Long uid, String oldPass, String newPass, String mailCode);

    /**
     * 发送"修改密码"邮箱验证码（已登录）：验证码发到用户自己邮箱，存 changeMail:{uid} 5 分钟
     *
     * @param uid 当前登录用户 id
     */
    void sendChangeMail(Long uid);

    /**
     * 发送"忘记密码"重置验证码（未登录）：发到指定邮箱，存 resetCode:{email} 5 分钟。
     * 为防邮箱枚举，邮箱不存在时也直接返回（不抛错）。
     *
     * @param email 目标邮箱
     */
    void sendResetCode(String email);

    /**
     * 忘记密码（未登录）：校验邮箱验证码 → 重置密码（MD5）→ 踢掉该用户所有 refresh token
     *
     * @param email   注册邮箱
     * @param code    邮箱验证码
     * @param newPass 新密码明文
     */
    void forgotPassword(String email, String code, String newPass);

    /**
     * 更新个人信息：手机号/性别/头像，只更新非空字段，返回更新后的用户（不含密码）
     *
     * @param uid 当前登录用户 id（网关注入的 userId）
     * @param dto 要修改的字段
     */
    User updateInfo(Long uid, UpdateInfoDto dto);
}

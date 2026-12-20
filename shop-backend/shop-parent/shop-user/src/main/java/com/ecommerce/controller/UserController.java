package com.ecommerce.controller;

import cn.hutool.captcha.CaptchaUtil;
import cn.hutool.captcha.CircleCaptcha;
import com.ecommerce.dto.ChangePasswordDto;
import com.ecommerce.dto.ForgotPasswordDto;
import com.ecommerce.dto.UpdateInfoDto;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.service.IUserService;
import com.qiniu.util.Auth;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 用户模块接口
 *
 * <p>统一约定：成功 HTTP 200 + 业务数据；业务失败抛 BusinessException，由全局异常处理器
 * 转成 HTTP 400 + {"message":"..."}。</p>
 */
@RestController
@RequestMapping("/shop/user")
public class UserController {

    @Autowired
    private IUserService userService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Value("${qiniu.ak}")
    private String ak;

    @Value("${qiniu.sk}")
    private String sk;

    @Value("${qiniu.bucket}")
    private String bucket;

    @RequestMapping("/test")
    public String test() {
        return "user test";
    }

    // ==================== 注册相关 ====================

    /**
     * 图形验证码：直接输出图片流，并把图形码存 redis 5 分钟。
     *
     * <p>key 由前端每次刷新时随机生成（与邮箱无关），所以图形码在"还没输邮箱"时也能正常显示；
     * 点"发送邮箱验证码"时把同一个 key 带过来，后端用它校验。</p>
     */
    @RequestMapping("/verify")
    public void getVerify(String key, HttpServletResponse response) throws IOException {
        CircleCaptcha captcha = CaptchaUtil.createCircleCaptcha(200, 100, 4, 20);
        String code = captcha.getCode().toLowerCase();
        redisTemplate.opsForValue().set("captcha:" + key, code, 5, TimeUnit.MINUTES);
        response.setContentType("image/png");
        captcha.write(response.getOutputStream());
    }

    /**
     * 发送邮箱验证码（前置：图形验证码校验通过）
     */
    @RequestMapping("/sendMail")
    public String sendMail(String mail, String key, String code) {
        userService.sendMailCode(mail, key, code);
        return "邮件已发送";
    }

    /**
     * 注册，邮箱验证码放在 query 参数（与前端约定一致）
     */
    @RequestMapping("/register")
    public String register(@RequestBody User user, String mailCode) {
        return userService.register(user, mailCode);
    }

    // ==================== 登录 / 双 token ====================

    /**
     * 登录：发 access token（JWT，响应体返回）+ refresh token（写进 HttpOnly Cookie）
     */
    @RequestMapping("/login")
    public Map<String, Object> login(@RequestBody User user, HttpServletResponse response) {
        Map<String, Object> result = userService.login(user.getUname(), user.getUpass());
        if (result == null) {
            // 统一走全局异常处理器 → 400 + {message}
            throw new BusinessException("用户名或密码错误");
        }
        // refresh token 写进 HttpOnly Cookie（7天），响应体里不放它
        setRefreshCookie(response, (String) result.get("refreshToken"));
        Map<String, Object> body = new HashMap<>();
        body.put("accessToken", result.get("accessToken"));
        body.put("user", result.get("user"));
        return body;
    }

    /**
     * 刷新 access token（免密核心）：只靠 Cookie 里的 refresh_token，不需要 access token
     */
    @RequestMapping("/refresh")
    public Map<String, Object> refresh(HttpServletRequest request, HttpServletResponse response) {
        String refreshToken = getRefreshCookie(request);
        Map<String, Object> result = userService.refresh(refreshToken);
        if (result == null) {
            // 401 表示"需要重新登录"，前端会清登录态跳登录页
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return null;
        }
        // 旋转：新 refresh token 写回 Cookie
        setRefreshCookie(response, (String) result.get("refreshToken"));
        Map<String, Object> body = new HashMap<>();
        body.put("accessToken", result.get("accessToken"));
        body.put("user", result.get("user"));
        return body;
    }

    /**
     * 退出登录：删 redis 里的 refresh token + 清 Cookie
     */
    @RequestMapping("/logout")
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        userService.logout(getRefreshCookie(request));
        clearRefreshCookie(response);
    }

    // ==================== 修改密码 / 个人信息 ====================

    /**
     * 修改密码（需要登录）：原密码 或 邮箱验证码 二选一即可
     * 当前用户从网关注入的 userId 请求头取，不接受前端传 uid
     */
    @PostMapping("/changePassword")
    public String changePassword(@RequestHeader(value = "userId", required = false) Long uid,
                                 @RequestBody ChangePasswordDto dto) {
        if (uid == null) {
            throw new BusinessException("未登录或登录已过期");
        }
        userService.changePassword(uid, dto.getOldPass(), dto.getNewPass(), dto.getMailCode());
        return "密码修改成功";
    }

    /**
     * 发送"修改密码"邮箱验证码（需要登录）：验证码发到用户自己邮箱
     * 忘记原密码时，改密页用这个代替原密码校验
     */
    @PostMapping("/sendChangeMail")
    public String sendChangeMail(@RequestHeader(value = "userId", required = false) Long uid) {
        if (uid == null) {
            throw new BusinessException("未登录或登录已过期");
        }
        userService.sendChangeMail(uid);
        return "验证码已发送";
    }

    /**
     * 发送"忘记密码"重置验证码（无需登录）：发到指定邮箱
     * 防枚举：邮箱不存在也提示"已发送"，不暴露是否注册
     */
    @PostMapping("/sendResetCode")
    public String sendResetCode(String email) {
        userService.sendResetCode(email);
        return "邮件已发送";
    }

    /**
     * 忘记密码（无需登录）：邮箱验证码 + 新密码，重置密码
     */
    @PostMapping("/forgotPassword")
    public String forgotPassword(@RequestBody ForgotPasswordDto dto) {
        userService.forgotPassword(dto.getEmail(), dto.getCode(), dto.getNewPass());
        return "密码重置成功";
    }

    /**
     * 更新个人信息（需要登录）：手机号 / 性别 / 头像，返回更新后的用户
     */
    @PutMapping("/updateInfo")
    public Map<String, Object> updateInfo(@RequestHeader(value = "userId", required = false) Long uid,
                                          @RequestBody UpdateInfoDto dto) {
        if (uid == null) {
            throw new BusinessException("未登录或登录已过期");
        }
        User user = userService.updateInfo(uid, dto);
        Map<String, Object> body = new HashMap<>();
        body.put("user", user);
        return body;
    }

    // ==================== 七牛上传凭证 ====================

    /**
     * 生成七牛云上传凭证：前端拿它把图片直接传到七牛
     */
    @RequestMapping("/getUploadToken")
    public String getUploadToken() {
        if (isBlank(ak) || isBlank(sk) || isBlank(bucket)) {
            throw new BusinessException("七牛云存储未配置，请设置 QINIU_ACCESS_KEY / QINIU_SECRET_KEY / QINIU_BUCKET");
        }
        Auth auth = Auth.create(ak, sk);
        return auth.uploadToken(bucket);
    }

    // ==================== Cookie 工具方法 ====================

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /**
     * 写 refresh cookie：HttpOnly = JS 读不到，防 XSS 偷
     */
    private void setRefreshCookie(HttpServletResponse response, String refreshToken) {
        Cookie cookie = new Cookie("refresh_token", refreshToken);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(7 * 24 * 60 * 60); // 7天
        response.addCookie(cookie);
    }

    /**
     * 从请求里取 refresh cookie
     */
    private String getRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie c : cookies) {
                if ("refresh_token".equals(c.getName())) {
                    return c.getValue();
                }
            }
        }
        return null;
    }

    /**
     * 清 refresh cookie：Max-Age=0 立即过期
     */
    private void clearRefreshCookie(HttpServletResponse response) {
        Cookie cookie = new Cookie("refresh_token", "");
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        response.addCookie(cookie);
    }
}

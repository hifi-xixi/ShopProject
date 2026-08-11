package com.ecommerce.controller;

import cn.hutool.captcha.CaptchaUtil;
import cn.hutool.captcha.CircleCaptcha;
import com.ecommerce.entity.User;
import com.ecommerce.service.IUserService;
import com.qiniu.util.Auth;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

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

    // 1. 图形验证码：生成图片，并把答案存 redis（key = mail:code，60秒）
    @RequestMapping("/verify")
    public void getVerify(String mail, HttpServletResponse response) throws IOException {
        CircleCaptcha captcha = CaptchaUtil.createCircleCaptcha(200, 100, 4, 20);
        String code = captcha.getCode().toLowerCase();
        redisTemplate.opsForValue().set(mail + ":" + code, "1", 60, TimeUnit.SECONDS);
        response.setContentType("image/png");
        captcha.write(response.getOutputStream());
    }

    // 2. 发送邮箱验证码
    @RequestMapping("/sendMail")
    public String sendMail(String mail, String code) {
        userService.sendMailCode(mail, code);
        return "邮件已发送";
    }

    // 3. 注册（user 走 JSON body，mailCode 走参数）
    @RequestMapping("/register")
    public String register(@RequestBody User user, String mailCode) {
        return userService.register(user, mailCode);
    }

    // 4. 登录（查不到返回 null）
    @RequestMapping("/login")
    public User login(String uname, String upass) {
        return userService.login(uname, upass);
    }

    // 5. 七牛云上传凭证
    @RequestMapping("/getUploadToken")
    public String getUploadToken() {
        Auth auth = Auth.create(ak, sk);
        return auth.uploadToken(bucket);
    }
}

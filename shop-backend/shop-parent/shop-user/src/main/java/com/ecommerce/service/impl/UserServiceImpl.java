package com.ecommerce.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ecommerce.entity.User;
import com.ecommerce.mapper.UserMapper;
import com.ecommerce.service.IUserService;
import cn.hutool.crypto.SecureUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.UUID;
import java.util.concurrent.TimeUnit;


@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    @Autowired
    private JavaMailSender sender;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Value("${spring.mail.username}")
    private String from;

    @Override
    public void sendMailCode(String toMain, String code) {

        Boolean exists = redisTemplate.hasKey(toMain + ":" + code.toLowerCase());
        if (exists == null || !exists) {
            throw new RuntimeException("图形验证码错误或已过期");
        }
        redisTemplate.delete(toMain + ":" + code);


        String mailCode = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        redisTemplate.opsForValue().set("mailCode:" + toMain, mailCode, 5, TimeUnit.MINUTES);


        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(toMain);
        message.setSubject("电商平台的注册验证");
        message.setText("欢迎注册电商平台，这是你的邮箱验证码：" + mailCode);
        sender.send(message);
    }




    @Override
    public String register(User user, String mailCode) {
        // 校验邮箱验证码
        String stored = redisTemplate.opsForValue().get("mailCode:" + user.getEmail());
        if (stored == null || !stored.equals(mailCode)) {
            throw new RuntimeException("邮箱验证码错误或已过期");
        }
        redisTemplate.delete("mailCode:" + user.getEmail());

        // 唯一性校验
        if (baseMapper.countByUname(user.getUname()) > 0) {
            throw new RuntimeException("用户名已存在");
        }
        if (baseMapper.countByEmail(user.getEmail()) > 0) {
            throw new RuntimeException("邮箱已被注册");
        }
        if (baseMapper.countByPhone(user.getPhone()) > 0) {
            throw new RuntimeException("手机号已被注册");
        }

        // 密码MD5加密 + 补创建时间
        user.setUpass(SecureUtil.md5(user.getUpass()));
        user.setCreateTime(new Date());

        baseMapper.insertUser(user);
        return "注册成功";
    }

    @Override
    public User login(String uname, String upass) {
        return baseMapper.selectByUnameAndPass(uname, SecureUtil.md5(upass));
    }
}

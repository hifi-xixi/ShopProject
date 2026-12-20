package com.ecommerce.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ecommerce.config.RabbitConfig;
import com.ecommerce.dto.UpdateInfoDto;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.UserMapper;
import com.ecommerce.service.IUserService;
import com.ecommerce.util.JwtUtil;
import com.ecommerce.util.PasswordUtil;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import lombok.extern.slf4j.Slf4j;

/**
 * 用户服务实现：注册 / 登录 / 双 token / 修改密码 / 个人信息
 *
 * <p>注册成功 / 登录成功后，把 uid 以消息形式投递给优惠券服务（{@link RabbitTemplate}），
 * 由下游 shop-coupon 消费后自动发券。发消息失败只记日志，绝不影响注册、登录主流程。</p>
 */
@Slf4j
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    @Autowired
    private JavaMailSender sender;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JwtUtil jwtUtil;   // 公共模块里的 JWT 工具类

    /** RabbitMQ 消息模板：登录/注册后把发券消息投递给优惠券服务 */
    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Value("${spring.mail.username}")
    private String from;       // 程序用来发邮件的邮箱

    // ==================== 注册相关 ====================

    @Override
    public void sendMailCode(String toMail, String key, String code) {
        // 先校验图形验证码：verify 接口按 key 存了 5 分钟（key 与邮箱无关，前端刷新时随机生成）
        String stored = redisTemplate.opsForValue().get("captcha:" + key);
        if (stored == null || !stored.equalsIgnoreCase(code)) {
            throw new BusinessException("图形验证码错误或已过期");
        }
        // 图形码只能验证一次，用完删掉
        redisTemplate.delete("captcha:" + key);

        // 生成 6 位邮箱验证码，存 5 分钟，注册时校验
        String mailCode = generateMailCode();
        redisTemplate.opsForValue().set("mailCode:" + toMail, mailCode, 5, TimeUnit.MINUTES);

        // 发邮件
        sendSimpleMail(toMail, "电商平台的注册验证", "欢迎注册电商平台，这是你的邮箱验证码：" + mailCode);
    }

    @Override
    public String register(User user, String mailCode) {
        if (user.getUpass() == null || user.getUpass().length() < 6) {
            throw new BusinessException("密码至少6位");
        }
        // ① 校验邮箱验证码（发邮件时存了 5 分钟）
        String stored = redisTemplate.opsForValue().get("mailCode:" + user.getEmail());
        if (stored == null || !stored.equals(mailCode)) {
            throw new BusinessException("邮箱验证码错误或已过期");
        }
        redisTemplate.delete("mailCode:" + user.getEmail());

        // ② 唯一性校验
        if (baseMapper.countByUname(user.getUname()) > 0) {
            throw new BusinessException("用户名已存在");
        }
        if (baseMapper.countByEmail(user.getEmail()) > 0) {
            throw new BusinessException("邮箱已被注册");
        }
        if (baseMapper.countByPhone(user.getPhone()) > 0) {
            throw new BusinessException("手机号已被注册");
        }

        // ③ 密码使用 BCrypt 哈希后入库
        user.setUpass(PasswordUtil.hash(user.getUpass()));
        user.setCreateTime(new Date());

        baseMapper.insertUser(user);

        // 注册成功：投递"发新人券"消息，由 shop-coupon 消费后自动发券
        //（发消息失败不影响注册，只记日志；可靠性由 publisher confirm + 消费端手动确认兜底）
        sendCouponMessage(RabbitConfig.ROUTING_REGISTER, user.getUid());

        return "注册成功";
    }

    // ==================== 登录 / 双 token ====================

    @Override
    public Map<String, Object> login(String uname, String upass) {
        // 先按用户名取用户，再用 BCrypt 校验密码（兼容历史 MD5 哈希）
        User user = baseMapper.selectByUname(uname);
        if (user == null || !PasswordUtil.matches(upass, user.getUpass())) {
            // 由 Controller 抛 BusinessException → 400，这里返回 null 表示"登录失败"
            return null;
        }
        // 历史 MD5 哈希在登录成功后透明升级为 BCrypt
        if (PasswordUtil.needsUpgrade(user.getUpass())) {
            update(new LambdaUpdateWrapper<User>()
                    .eq(User::getUid, user.getUid())
                    .set(User::getUpass, PasswordUtil.hash(upass)));
        }

        // 返回给前端前抹掉密码 hash，避免把密文泄露出去
        user.setUpass(null);

        // 登录成功：投递"记录连续登录"消息，由 shop-coupon 消费后判断是否发奖励券
        //（发消息失败不影响登录，只记日志）
        sendCouponMessage(RabbitConfig.ROUTING_LOGIN, user.getUid());

        // access token：JWT，无状态、自校验，默认 15 分钟
        String accessToken = jwtUtil.createToken(user.getUid(), user.getUname());

        // refresh token：随机串，存 redis 7 天，是"免密登录"的本体
        String refreshToken = generateToken();
        redisTemplate.opsForValue().set("token:refresh:" + refreshToken,
                user.getUid().toString(), 7, TimeUnit.DAYS);

        Map<String, Object> result = new HashMap<>();
        result.put("accessToken", accessToken);
        result.put("refreshToken", refreshToken); // 这个由 Controller 写进 HttpOnly Cookie，不进响应体
        result.put("user", user);
        return result;
    }

    @Override
    public Map<String, Object> refresh(String refreshToken) {
        if (refreshToken == null) {
            return null; // 没有 refresh token，视为未登录
        }
        // 这个 refresh token 在 redis 里还活着吗？
        String uid = redisTemplate.opsForValue().get("token:refresh:" + refreshToken);
        if (uid == null) {
            return null; // 已过期/已被删除 → 免密失败
        }

        User user = baseMapper.selectById(Long.valueOf(uid));
        if (user == null) {
            return null;
        }
        // 返回给前端前抹掉密码 hash
        user.setUpass(null);

        // 免密续期也算"当天活跃"：用户一直不退出登录、每天靠 refresh 自动续期时，
        // 连续登录天数靠这里累加（消费端 loginReward 对"同一天重复调用"是幂等的，不会多加）
        sendCouponMessage(RabbitConfig.ROUTING_LOGIN, user.getUid());

        // 旋转：旧的 refresh token 作废，发一个新的（防止旧 token 被盗用）
        redisTemplate.delete("token:refresh:" + refreshToken);
        String newRefreshToken = generateToken();
        redisTemplate.opsForValue().set("token:refresh:" + newRefreshToken, uid, 7, TimeUnit.DAYS);

        String accessToken = jwtUtil.createToken(user.getUid(), user.getUname());
        Map<String, Object> result = new HashMap<>();
        result.put("accessToken", accessToken);
        result.put("refreshToken", newRefreshToken);
        result.put("user", user);
        return result;
    }

    @Override
    public void logout(String refreshToken) {
        // 删掉 redis 里的 refresh token，免密登录就失效了
        if (refreshToken != null) {
            redisTemplate.delete("token:refresh:" + refreshToken);
        }
    }

    // ==================== 修改密码 / 个人信息 ====================

    @Override
    public void changePassword(Long uid, String oldPass, String newPass, String mailCode) {
        // ① 新密码合法性
        if (newPass == null || newPass.length() < 6) {
            throw new BusinessException("新密码至少6位");
        }

        User user = getById(uid);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }

        // ② 两种凭证二选一：原密码正确 或 邮箱验证码正确
        boolean oldOk = oldPass != null && !oldPass.isBlank()
                && PasswordUtil.matches(oldPass, user.getUpass());

        boolean codeOk = false;
        if (mailCode != null && !mailCode.isBlank()) {
            String stored = redisTemplate.opsForValue().get("changeMail:" + uid);
            codeOk = stored != null && stored.equalsIgnoreCase(mailCode);
            if (codeOk) {
                // 验证码只能验证一次，用完删掉
                redisTemplate.delete("changeMail:" + uid);
            }
        }

        if (!oldOk && !codeOk) {
            throw new BusinessException("原密码不正确或邮箱验证码错误");
        }

        // ③ 更新密码
        update(new LambdaUpdateWrapper<User>()
                .eq(User::getUid, uid)
                .set(User::getUpass, PasswordUtil.hash(newPass)));

        // ④ 安全考虑：密码已改，让该用户所有 refresh token 失效，强制重新登录
        deleteRefreshTokensByUid(uid);
    }

    @Override
    public void sendChangeMail(Long uid) {
        User user = getById(uid);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        String email = user.getEmail();
        if (email == null || email.isBlank()) {
            throw new BusinessException("当前账号未绑定邮箱，无法使用邮箱验证");
        }
        // 生成 6 位验证码，按 uid 隔离存 5 分钟（跟注册的 mailCode:{邮箱} 互不干扰）
        String code = generateMailCode();
        redisTemplate.opsForValue().set("changeMail:" + uid, code, 5, TimeUnit.MINUTES);
        sendSimpleMail(email, "电商平台·修改密码验证", "你的修改密码验证码是：" + code + "（5分钟内有效）");
    }

    @Override
    public void sendResetCode(String email) {
        if (email == null || email.isBlank()) {
            throw new BusinessException("请输入邮箱");
        }
        // 防枚举：邮箱不存在也直接返回（提示已发送），不暴露"是否注册"
        User user = getByEmail(email);
        if (user == null) {
            return;
        }
        String code = generateMailCode();
        redisTemplate.opsForValue().set("resetCode:" + email, code, 5, TimeUnit.MINUTES);
        sendSimpleMail(email, "电商平台·找回密码", "你的重置密码验证码是：" + code + "（5分钟内有效）");
    }

    @Override
    public void forgotPassword(String email, String code, String newPass) {
        if (email == null || email.isBlank()) {
            throw new BusinessException("请输入邮箱");
        }
        if (newPass == null || newPass.length() < 6) {
            throw new BusinessException("新密码至少6位");
        }
        // ① 校验邮箱验证码（发邮件时存了 5 分钟）
        String stored = redisTemplate.opsForValue().get("resetCode:" + email);
        if (stored == null || !stored.equalsIgnoreCase(code)) {
            throw new BusinessException("验证码错误或已过期");
        }
        // 验证码只能验证一次，用完删掉
        redisTemplate.delete("resetCode:" + email);

        // ② 邮箱必须已注册
        User user = getByEmail(email);
        if (user == null) {
            throw new BusinessException("该邮箱未注册");
        }

        // ③ 重置密码
        update(new LambdaUpdateWrapper<User>()
                .eq(User::getUid, user.getUid())
                .set(User::getUpass, PasswordUtil.hash(newPass)));

        // ④ 安全考虑：密码已改，让该用户所有 refresh token 失效，强制重新登录
        deleteRefreshTokensByUid(user.getUid());
    }

    @Override
    public User updateInfo(Long uid, UpdateInfoDto dto) {
        User user = getById(uid);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }

        // 手机号：非空就校验格式 + 唯一（排除自己）
        if (dto.getPhone() != null && !dto.getPhone().isBlank()) {
            String phone = dto.getPhone();
            if (!phone.matches("^1\\d{10}$")) {
                throw new BusinessException("手机号格式不正确");
            }
            Long cnt = count(new LambdaQueryWrapper<User>()
                    .eq(User::getPhone, phone)
                    .ne(User::getUid, uid));
            if (cnt > 0) {
                throw new BusinessException("手机号已被其他账号使用");
            }
            user.setPhone(phone);
        }
        // 性别
        if (dto.getSex() != null && !dto.getSex().isBlank()) {
            user.setSex(dto.getSex());
        }
        // 头像：key 是七牛上传后的文件名；传空字符串表示"换回默认头像"，清空 photo
        // 注意：MyBatis-Plus updateById 默认跳过 null 字段，所以清空用 "" 而不是 null
        if (dto.getPhoto() != null) {
            user.setPhoto(dto.getPhoto().isBlank() ? "" : dto.getPhoto());
        }

        // 只更新非空字段，把改好的用户存回去
        updateById(user);

        // 返回给前端前抹掉密码 hash
        user.setUpass(null);
        return user;
    }

    // ==================== 私有工具方法 ====================

    /**
     * 向优惠券服务投递消息（exchange.direct.coupon + 指定路由键，消息体为 uid）。
     *
     * <p>每次发消息都带一个唯一的 CorrelationData（messageId），MQ 的 ack/return 回调
     * 就能精确知道是哪条消息、有没有投递成功。发送失败（如 MQ 暂时不可达）只记日志，
     * 绝不抛异常影响注册/登录主流程。</p>
     *
     * @param routingKey 路由键：coupon.login / coupon.register
     * @param uid        用户id，作为消息体
     */
    private void sendCouponMessage(String routingKey, Long uid) {
        // messageId 全局唯一，可靠性投递时用来对账
        CorrelationData data = new CorrelationData(UUID.randomUUID().toString());
        try {
            // 消息体用 String 传输，下游以 String 接收后解析，避免默认序列化器不兼容
            rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, routingKey, String.valueOf(uid), data);
        } catch (Exception e) {
            log.error("优惠券消息投递失败 routingKey={} uid={}，messageId={}",
                    routingKey, uid, data.getId(), e);
        }
    }

    /**
     * 按邮箱查用户（注册/忘记密码都用）
     */
    private User getByEmail(String email) {
        return getOne(new LambdaQueryWrapper<User>().eq(User::getEmail, email), false);
    }

    /**
     * 生成 6 位邮箱验证码（注册 / 改密 / 找回密码共用）
     */
    private String generateMailCode() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 6);
    }

    /**
     * 发一封普通文本邮件（注册 / 改密 / 找回密码共用）
     */
    private void sendSimpleMail(String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        sender.send(message);
    }

    /**
     * 生成加密安全的随机 refresh token（256 位熵，不可预测）
     */
    private String generateToken() {
        byte[] bytes = new byte[32];          // 32 字节 = 256 位熵
        new SecureRandom().nextBytes(bytes);  // 密码学安全随机数
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * 删除某个用户的所有 refresh token（改密/封号等场景用）
     *
     * <p>refresh token 的 key 是 token:refresh:{token}，value 存的是 uid，
     * 所以需要扫一遍，把 value == uid 的都删掉。改密是低频操作，用 keys 扫描可以接受。</p>
     *
     * @param uid 用户 id
     */
    private void deleteRefreshTokensByUid(Long uid) {
        String uidStr = String.valueOf(uid);
        Set<String> keys = redisTemplate.keys("token:refresh:*");
        if (keys == null || keys.isEmpty()) {
            return;
        }
        for (String key : keys) {
            String val = redisTemplate.opsForValue().get(key);
            if (uidStr.equals(val)) {
                redisTemplate.delete(key);
            }
        }
    }
}

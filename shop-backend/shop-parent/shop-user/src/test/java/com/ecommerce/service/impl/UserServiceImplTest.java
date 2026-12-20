package com.ecommerce.service.impl;

import cn.hutool.crypto.SecureUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ecommerce.config.RabbitConfig;
import com.ecommerce.entity.User;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.UserMapper;
import com.ecommerce.util.JwtUtil;
import com.ecommerce.util.PasswordUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    // MyBatis-Plus lambda wrappers need the entity's TableInfo cache in plain unit tests.
    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), User.class);
    }

    @Mock
    private UserMapper userMapper;
    @Mock
    private JavaMailSender mailSender;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private JwtUtil jwtUtil;
    @Mock
    private RabbitTemplate rabbitTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;

    @InjectMocks
    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(userService, "baseMapper", userMapper);
        ReflectionTestUtils.setField(userService, "from", "noreply@example.com");
    }

    private User userWithHash(String passwordHash) {
        User user = new User();
        user.setUid(7L);
        user.setUname("alice");
        user.setEmail("alice@example.com");
        user.setUpass(passwordHash);
        return user;
    }

    @Test
    void loginWithValidBcryptPasswordReturnsTokensAndHidesHash() {
        when(userMapper.selectByUname("alice")).thenReturn(userWithHash(PasswordUtil.hash("secret123")));
        when(jwtUtil.createToken(7L, "alice")).thenReturn("access-token");
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        Map<String, Object> result = userService.login("alice", "secret123");

        assertNotNull(result);
        assertEquals("access-token", result.get("accessToken"));
        assertNotNull(result.get("refreshToken"));
        assertNull(((User) result.get("user")).getUpass());
        verify(valueOps).set(startsWith("token:refresh:"), eq("7"), eq(7L), eq(TimeUnit.DAYS));
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.EXCHANGE), eq(RabbitConfig.ROUTING_LOGIN),
                eq("7"), any(CorrelationData.class));
    }

    @Test
    void loginWithWrongPasswordReturnsNull() {
        when(userMapper.selectByUname("alice")).thenReturn(userWithHash(PasswordUtil.hash("secret123")));

        assertNull(userService.login("alice", "wrong-password"));

        verifyNoInteractions(jwtUtil, rabbitTemplate);
    }

    @Test
    void loginWithLegacyMd5HashUpgradesItToBcrypt() {
        when(userMapper.selectByUname("alice")).thenReturn(userWithHash(SecureUtil.md5("secret123")));
        when(jwtUtil.createToken(7L, "alice")).thenReturn("access-token");
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        assertNotNull(userService.login("alice", "secret123"));

        verify(userMapper).update(isNull(), any(LambdaUpdateWrapper.class));
    }

    @Test
    void registerWithValidCodeHashesPasswordAndInsertsUser() {
        User user = new User();
        user.setUname("newuser");
        user.setUpass("secret123");
        user.setEmail("new@example.com");
        user.setPhone("13800000000");
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("mailCode:new@example.com")).thenReturn("123456");
        when(userMapper.countByUname("newuser")).thenReturn(0);
        when(userMapper.countByEmail("new@example.com")).thenReturn(0);
        when(userMapper.countByPhone("13800000000")).thenReturn(0);
        when(userMapper.insertUser(any(User.class))).thenAnswer(invocation -> {
            User inserted = invocation.getArgument(0);
            inserted.setUid(99L);
            return 1;
        });

        String result = userService.register(user, "123456");

        assertEquals("注册成功", result);
        assertTrue(user.getUpass().startsWith("$2"));
        assertTrue(PasswordUtil.matches("secret123", user.getUpass()));
        verify(redisTemplate).delete("mailCode:new@example.com");
        verify(rabbitTemplate).convertAndSend(eq(RabbitConfig.EXCHANGE), eq(RabbitConfig.ROUTING_REGISTER),
                eq("99"), any(CorrelationData.class));
    }

    @Test
    void registerRejectsShortPassword() {
        User user = new User();
        user.setUpass("12345");

        assertThrows(BusinessException.class, () -> userService.register(user, "123456"));

        verifyNoInteractions(userMapper, redisTemplate, rabbitTemplate);
    }

    @Test
    void registerRejectsInvalidMailCode() {
        User user = new User();
        user.setUname("newuser");
        user.setUpass("secret123");
        user.setEmail("new@example.com");
        user.setPhone("13800000000");
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("mailCode:new@example.com")).thenReturn("000000");

        assertThrows(BusinessException.class, () -> userService.register(user, "123456"));

        verifyNoInteractions(userMapper, rabbitTemplate);
    }

    @Test
    void refreshWhenUserWasDeletedReturnsNull() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("token:refresh:old-token")).thenReturn("7");
        when(userMapper.selectById(7L)).thenReturn(null);

        assertNull(userService.refresh("old-token"));

        verifyNoInteractions(jwtUtil, rabbitTemplate);
    }

    @Test
    void refreshRotatesTokenAndReturnsNewAccessToken() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("token:refresh:old-token")).thenReturn("7");
        when(userMapper.selectById(7L)).thenReturn(userWithHash(PasswordUtil.hash("secret123")));
        when(jwtUtil.createToken(7L, "alice")).thenReturn("new-access-token");

        Map<String, Object> result = userService.refresh("old-token");

        assertNotNull(result);
        assertEquals("new-access-token", result.get("accessToken"));
        assertNotNull(result.get("refreshToken"));
        verify(redisTemplate).delete("token:refresh:old-token");
        verify(valueOps).set(startsWith("token:refresh:"), eq("7"), eq(7L), eq(TimeUnit.DAYS));
    }

    @Test
    void changePasswordWithCorrectOldPasswordUpdatesHash() {
        when(userMapper.selectById(7L)).thenReturn(userWithHash(PasswordUtil.hash("correct")));
        when(redisTemplate.keys("token:refresh:*")).thenReturn(Collections.emptySet());

        userService.changePassword(7L, "correct", "newpass123", null);

        verify(userMapper).update(isNull(), any(LambdaUpdateWrapper.class));
        verify(redisTemplate).keys("token:refresh:*");
    }

    @Test
    void changePasswordWithWrongOldPasswordIsRejected() {
        when(userMapper.selectById(7L)).thenReturn(userWithHash(PasswordUtil.hash("correct")));

        assertThrows(BusinessException.class,
                () -> userService.changePassword(7L, "wrong", "newpass123", null));

        verify(userMapper, never()).update(isNull(), any(LambdaUpdateWrapper.class));
        verify(redisTemplate, never()).delete(anyString());
    }
}

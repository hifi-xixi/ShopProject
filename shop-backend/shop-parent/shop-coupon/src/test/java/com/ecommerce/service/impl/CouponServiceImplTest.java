package com.ecommerce.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.ecommerce.entity.Coupon;
import com.ecommerce.entity.UserCoupon;
import com.ecommerce.mapper.CouponMapper;
import com.ecommerce.mapper.UserCouponMapper;
import com.ecommerce.vo.CouponVo;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 优惠券中心分页测试：登录奖励券与手动券合并后统一分页，总数准确、第一页不超长。
 */
@ExtendWith(MockitoExtension.class)
class CouponServiceImplTest {

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Coupon.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), UserCoupon.class);
    }

    @Mock
    private CouponMapper couponMapper;
    @Mock
    private UserCouponMapper userCouponMapper;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;

    private CouponServiceImpl couponService;

    @BeforeEach
    void setUp() {
        couponService = new CouponServiceImpl(couponMapper, userCouponMapper, redisTemplate);
    }

    private Coupon coupon(long cid, String name, int grantType, int grantScene) {
        Coupon c = new Coupon();
        c.setCid(cid);
        c.setName(name);
        c.setGrantType(grantType);
        c.setGrantScene(grantScene);
        c.setStatus(1);
        c.setCouponType(1);
        c.setDiscountValue(new BigDecimal("10"));
        c.setTotal(100);
        c.setSendCount(1);
        return c;
    }

    @Test
    void centerMergesRewardCouponsIntoPagedResultAndKeepsTotalAccurate() {
        Coupon reward = coupon(6L, "Login reward", 1, 2);
        Coupon manual1 = coupon(4L, "Manual 1", 2, 0);
        Coupon manual2 = coupon(3L, "Manual 2", 2, 0);
        when(couponMapper.selectList(any())).thenReturn(List.of(reward), List.of(reward), List.of(manual1, manual2));
        when(couponMapper.selectCount(any())).thenReturn(3L);
        when(userCouponMapper.selectCount(any())).thenReturn(0L);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("login:streak:42")).thenReturn("2026-12-20,7");

        IPage<CouponVo> page = couponService.center(1, 2, 42L);

        assertEquals(4, page.getTotal());
        assertEquals(2, page.getRecords().size());
        assertEquals(6L, page.getRecords().get(0).getCid());
        assertEquals(4L, page.getRecords().get(1).getCid());
        assertTrue(page.getRecords().get(0).getClaimable());
    }
}

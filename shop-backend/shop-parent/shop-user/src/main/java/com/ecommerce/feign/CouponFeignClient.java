package com.ecommerce.feign;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 优惠券微服务 Feign 客户端
 *
 * <p>注册成功/登录成功时，由用户服务调用优惠券服务发券。
 * 走 nacos 服务发现 + LoadBalancer 负载均衡，绕过网关直连。</p>
 */
@FeignClient(name = "shop-coupon")
public interface CouponFeignClient {

    /**
     * 注册成功：自动发放新人券
     */
    @PostMapping("/shop/coupon/grant/newUser")
    void grantNewUserCoupon(@RequestParam("uid") Long uid);

    /**
     * 登录成功：记录连续登录，达标自动发登录奖励券
     */
    @PostMapping("/shop/coupon/grant/loginReward")
    void loginReward(@RequestParam("uid") Long uid);
}

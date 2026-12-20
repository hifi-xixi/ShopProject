package com.ecommerce.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ecommerce.dto.CreateCouponDto;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.service.ICouponService;
import com.ecommerce.util.R;
import com.ecommerce.vo.CouponVo;
import com.ecommerce.vo.LoginRewardStatusVo;
import com.ecommerce.vo.UserCouponVo;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 优惠券接口
 *
 * <p>统一响应体 {@link R}：成功 HTTP 200 + code=200；业务失败 HTTP 400 + code=400（msg 是原因）。</p>
 *
 * <pre>
 * 公开（网关白名单，免登录）：GET  /api/shop/coupon/center      优惠券中心
 * 需登录（uid 从网关注入的 userId 头取，不接受前端传 uid）：
 *        POST /api/shop/coupon/add            添加优惠券（入参 DTO + @Valid）
 *        GET  /api/shop/coupon/my             我的优惠券
 *        POST /api/shop/coupon/claim/{cid}    领取
 * 内部接口（原 shop-user 通过 Feign 调用；已改为 RabbitMQ 消息驱动，这里保留做手工/调试触发，需带 X-Internal-Token）：
 *        POST /api/shop/coupon/grant/newUser       注册发新人券
 *        POST /api/shop/coupon/grant/loginReward   登录发奖励
 * </pre>
 */
@RestController
@RequestMapping("/shop/coupon")
public class CouponController {

    private final ICouponService couponService;

    /** 服务间调用凭证：内部发券接口只有 Feign 带上正确的 X-Internal-Token 才放行 */
    private final String internalToken;

    public CouponController(ICouponService couponService,
                            @Value("${service.internal-token}") String internalToken) {
        this.couponService = couponService;
        this.internalToken = internalToken;
    }

    /**
     * 从网关注入的 userId 头取当前登录用户，取不到说明没登录
     */
    private Long currentUid(Long uid) {
        if (uid == null) {
            throw new BusinessException("未登录或登录已过期");
        }
        return uid;
    }

    /**
     * 校验内部服务凭证：只有带了正确 X-Internal-Token 的 Feign 调用才放行
     */
    private void checkInternal(String token) {
        // 未配置内部凭证时一律拒绝（fail closed），避免空字符串与缺失请求头相互匹配而绕过校验；
        // 使用常量时间比较，降低逐字节比较带来的时序侧信道风险。
        if (internalToken == null || internalToken.isBlank()
                || token == null
                || !MessageDigest.isEqual(
                        token.getBytes(StandardCharsets.UTF_8),
                        internalToken.getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException("无权限调用内部接口");
        }
    }

    /**
     * 添加优惠券（后台）
     */
    @PostMapping("/add")
    public R<String> add(@Valid @RequestBody CreateCouponDto dto) {
        couponService.add(dto);
        return R.success("添加成功");
    }

    /**
     * 优惠券中心：可领取的券（免登录浏览）。
     * 已登录时网关注入 userId 头，第一页会追加"连续登录奖励券"并带条件领取状态。
     */
    @GetMapping("/center")
    public R<IPage<CouponVo>> center(@RequestHeader(value = "userId", required = false) Long uid,
                                     @RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "10") int size) {
        return R.success(couponService.center(page, size, uid));
    }

    /**
     * 我的优惠券（需登录，分页）
     */
    @GetMapping("/my")
    public R<IPage<UserCouponVo>> my(@RequestHeader(value = "userId", required = false) Long uid,
                                     @RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "10") int size) {
        return R.success(couponService.myCoupons(currentUid(uid), page, size));
    }

    /**
     * 领取优惠券（需登录）
     */
    @PostMapping("/claim/{cid}")
    public R<String> claim(@RequestHeader(value = "userId", required = false) Long uid,
                           @PathVariable Long cid) {
        couponService.claim(currentUid(uid), cid);
        return R.success("领取成功");
    }

    /**
     * 连续登录活动状态（需登录）：首页横幅用，展示当前天数/是否已领奖/还差几天
     */
    @GetMapping("/login/reward/status")
    public R<LoginRewardStatusVo> loginRewardStatus(@RequestHeader(value = "userId", required = false) Long uid) {
        return R.success(couponService.loginRewardStatus(currentUid(uid)));
    }

    /**
     * 内部接口：注册成功发新人券（shop-user 通过 Feign 调用）
     */
    @PostMapping("/grant/newUser")
    public R<Void> grantNewUser(@RequestHeader(value = "X-Internal-Token", required = false) String token,
                                @RequestParam Long uid) {
        checkInternal(token);
        couponService.grantNewUserCoupon(uid);
        return R.success();
    }

    /**
     * 内部接口：登录成功发连续登录奖励（shop-user 通过 Feign 调用）
     */
    @PostMapping("/grant/loginReward")
    public R<Void> loginReward(@RequestHeader(value = "X-Internal-Token", required = false) String token,
                               @RequestParam Long uid) {
        checkInternal(token);
        couponService.loginReward(uid);
        return R.success();
    }
}

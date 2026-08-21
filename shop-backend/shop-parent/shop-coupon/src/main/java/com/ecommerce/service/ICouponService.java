package com.ecommerce.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.ecommerce.dto.CreateCouponDto;
import com.ecommerce.entity.Coupon;
import com.ecommerce.vo.CouponVo;
import com.ecommerce.vo.LoginRewardStatusVo;
import com.ecommerce.vo.UserCouponVo;

/**
 * 优惠券服务
 *
 * <p>覆盖作业要求的全部点：添加券、优惠券中心列表、我的券列表、
 * 领取（防超发超领）、注册发新人券、连续登录发奖励。</p>
 */
public interface ICouponService extends IService<Coupon> {

    /**
     * 添加优惠券（后台/接口直接调用），入参是 DTO，与实体隔离
     */
    void add(CreateCouponDto dto);

    /**
     * 优惠券中心：可领取的券（手动获取 + 上架 + 在有效期内），分页，返回 VO。
     * 登录时(uid != null)会在第一页追加"连续登录奖励券"，带条件领取状态。
     */
    IPage<CouponVo> center(int page, int size, Long uid);

    /**
     * 我的优惠券：当前用户领到的券（含模板信息），分页
     */
    IPage<UserCouponVo> myCoupons(Long uid, int page, int size);

    /**
     * 领取优惠券：防超发（原子扣减 + 分布式锁）+ 防超领（每人限领 + 唯一键兜底）
     */
    void claim(Long uid, Long cid);

    /**
     * 注册成功：自动发放新人券（grant_scene=1 且上架的券）
     */
    void grantNewUserCoupon(Long uid);

    /**
     * 登录成功：记录连续登录天数，达标发放登录奖励券（grant_scene=2），每人只触发一次
     */
    void loginReward(Long uid);

    /**
     * 连续登录活动状态（前端首页横幅用）：当前天数 / 是否已领奖 / 还差几天
     */
    LoginRewardStatusVo loginRewardStatus(Long uid);

    /**
     * 还原优惠券（订单取消/超时关单后）：把 t_user_coupon 置回"未使用"。
     * 幂等：只有 use_status=2（使用中）的券才会被还原。
     */
    void restoreCoupon(Long userCouponId);
}

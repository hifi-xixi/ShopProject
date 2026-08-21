package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.UserCoupon;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户持有券 Mapper（订单服务读它校验/标记已用；优惠券服务拥有主写入逻辑）
 */
@Mapper
public interface UserCouponMapper extends BaseMapper<UserCoupon> {
}

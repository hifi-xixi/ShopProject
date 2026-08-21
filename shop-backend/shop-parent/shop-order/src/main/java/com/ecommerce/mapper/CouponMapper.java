package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.Coupon;
import org.apache.ibatis.annotations.Mapper;

/**
 * 优惠券模板 Mapper（订单服务与优惠券服务共用 shop_platform 库，这里只做读取，用于下单时校验券规则）
 */
@Mapper
public interface CouponMapper extends BaseMapper<Coupon> {
}

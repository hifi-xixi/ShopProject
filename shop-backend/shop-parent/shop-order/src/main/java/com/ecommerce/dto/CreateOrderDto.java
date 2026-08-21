package com.ecommerce.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 下单入参：商品项列表 + 收货地址 + 优惠券（可选）
 *
 * <p>商品项里的 psid/cnt 由前端传，但真实价格一律以数据库为准（服务端算价，不信任客户端）。
 * 优惠券 id 传 t_user_coupon.id，不传或传 null 表示不用券；抵扣金额由服务端计算。</p>
 */
@Data
public class CreateOrderDto {

    /** 商品项列表（SKU + 数量） */
    @NotEmpty(message = "订单至少需要一个商品")
    @Valid
    private List<CreateOrderItemDto> items;

    /** 收货地址 id */
    @NotNull(message = "请选择收货地址")
    private Long addressId;

    /** 使用的用户券 id（t_user_coupon.id），可空；空 = 不用优惠券 */
    private Long couponId;
}

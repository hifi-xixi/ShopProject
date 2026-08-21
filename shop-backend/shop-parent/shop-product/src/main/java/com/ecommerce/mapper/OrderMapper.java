package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.Order;
import org.apache.ibatis.annotations.Mapper;

/**
 * 订单 Mapper（消费端：按 id 读订单、改订单状态）
 *
 * <p>shop-product 拥有库存表，消费"下单"消息后扣库存并回写订单状态；
 * 订单与商品共用 shop_platform 库，这里直接读写 t_order。</p>
 */
@Mapper
public interface OrderMapper extends BaseMapper<Order> {
}

package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.OrderItem;
import org.apache.ibatis.annotations.Mapper;

/**
 * 订单明细 Mapper（消费端：按订单查明细，拿到 psid+cnt 逐个扣库存）
 */
@Mapper
public interface OrderItemMapper extends BaseMapper<OrderItem> {
}

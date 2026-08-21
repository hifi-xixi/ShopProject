package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.OrderItem;
import org.apache.ibatis.annotations.Mapper;

/**
 * 订单明细 Mapper（生产者侧：落单时批量插入，详情页按订单查明细）
 */
@Mapper
public interface OrderItemMapper extends BaseMapper<OrderItem> {
}

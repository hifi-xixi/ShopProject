package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.Order;
import org.apache.ibatis.annotations.Mapper;

/**
 * 订单 Mapper（生产者侧：落待处理订单、按订单号查详情）
 */
@Mapper
public interface OrderMapper extends BaseMapper<Order> {
}

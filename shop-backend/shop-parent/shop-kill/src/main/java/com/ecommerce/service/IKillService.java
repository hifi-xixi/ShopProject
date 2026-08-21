package com.ecommerce.service;

import com.ecommerce.dto.CreateKillOrderDto;
import com.ecommerce.vo.KillOrderVo;

import java.util.Map;

/**
 * 秒杀订单服务
 */
public interface IKillService {

    /**
     * 抢购：Redis Lua 预检（幂等 + 防超卖）→ DB 原子扣库存 → 落秒杀订单 → 投递延迟队列。
     *
     * @return {orderId, totalPrice}
     */
    Map<String, Object> createOrder(Long uid, CreateKillOrderDto dto);

    /**
     * 查询秒杀订单（校验归属）
     */
    KillOrderVo detail(Long uid, Long orderId);

    /**
     * 超时未支付关单：只有"待支付"能关（幂等），关单后回补秒杀库存并释放幂等标记。
     * 由 {@code KillOrderTimeoutListener} 触发。
     */
    void closeTimeoutOrder(Long orderId);
}

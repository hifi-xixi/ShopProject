package com.ecommerce.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ecommerce.entity.Order;
import com.ecommerce.entity.OrderItem;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.OrderItemMapper;
import com.ecommerce.mapper.OrderMapper;
import com.ecommerce.mapper.ProductStockMapper;
import com.ecommerce.service.IOrderConsumeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;

/**
 * 下单消息消费服务实现
 *
 * <p>核心是 {@link #deductAndConfirm(Long)}：<b>削峰填谷</b> —— 下单请求线程只负责
 * 建单+发消息，库存扣减在这里由 MQ 消费端按自己的速率执行。</p>
 *
 * <ul>
 *   <li><b>幂等</b>：只处理 status=1 的订单，重投消息直接跳过，防止重复扣库存。</li>
 *   <li><b>原子</b>：所有 SKU 在一个事务里扣，任一不足则整体回滚，不会出现"扣了几个、剩下没扣"。</li>
 * </ul>
 */
@Slf4j
@Service
public class OrderConsumeServiceImpl implements IOrderConsumeService {

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final ProductStockMapper stockMapper;

    public OrderConsumeServiceImpl(OrderMapper orderMapper,
                                   OrderItemMapper orderItemMapper,
                                   ProductStockMapper stockMapper) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.stockMapper = stockMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deductAndConfirm(Long orderId) {
        Order order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException("订单不存在 orderId=" + orderId);
        }

        // 幂等闸：只有"待处理"才扣库存；已确认/已失败的（重投消息）直接跳过
        if (order.getStatus() == null || order.getStatus() != 1) {
            log.info("订单 {} 状态已是 {}，跳过（幂等）", orderId, order.getStatus());
            return;
        }
        // 已关闭的订单不扣库存（用户可能在下单处理完成前就取消了订单）
        if (order.getPayStatus() != null && order.getPayStatus() == 3) {
            log.info("订单 {} 已关闭，跳过扣库存", orderId);
            return;
        }

        // 逐条原子扣减：stock >= cnt 才扣成功，返回受影响行数
        List<OrderItem> items = orderItemMapper.selectList(
                new LambdaQueryWrapper<OrderItem>().eq(OrderItem::getOrderId, orderId));
        if (items.isEmpty()) {
            throw new BusinessException("订单明细为空 orderId=" + orderId);
        }
        for (OrderItem item : items) {
            int rows = stockMapper.decStock(item.getPsid(), item.getCnt() == null ? 0 : item.getCnt());
            if (rows == 0) {
                // 库存不足 → 抛异常，整个事务回滚，之前的扣减一并撤销
                throw new BusinessException("库存不足: " + item.getProductName());
            }
        }

        // 全部扣减成功 → 已确认
        orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, orderId)
                .set(Order::getStatus, 2)
                .set(Order::getUpdateTime, new Date()));
        log.info("订单 {} 库存扣减完成，状态置为已确认", orderId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restock(Long orderId) {
        // 幂等闸：只有"已确认扣过库存(status=2) 且 未回补 且 已关闭"的订单才回补，
        // 防止消息重复投递导致重复加库存、也防止给从未扣过库存的订单凭空加库存
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, orderId)
                .eq(Order::getStatus, 2)
                .eq(Order::getRestockStatus, 0)
                .eq(Order::getPayStatus, 3)
                .set(Order::getRestockStatus, 1)
                .set(Order::getUpdateTime, new Date()));
        if (rows == 0) {
            log.info("订单 {} 无需回补库存（已回补或非关闭态），跳过", orderId);
            return;
        }
        List<OrderItem> items = orderItemMapper.selectList(
                new LambdaQueryWrapper<OrderItem>().eq(OrderItem::getOrderId, orderId));
        for (OrderItem item : items) {
            stockMapper.incStock(item.getPsid(), item.getCnt() == null ? 0 : item.getCnt());
        }
        log.info("订单 {} 库存回补完成", orderId);
    }
}

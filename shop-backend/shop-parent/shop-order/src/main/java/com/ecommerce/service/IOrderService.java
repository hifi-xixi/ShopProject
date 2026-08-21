package com.ecommerce.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ecommerce.dto.CreateOrderDto;
import com.ecommerce.vo.OrderDetailVo;
import com.ecommerce.vo.OrderListVo;

import java.util.Map;

/**
 * 订单服务
 *
 * <p>下单 = 轻活（落待处理订单 + 发 MQ）立即返回；扣库存由 shop-product 消费端异步做。</p>
 */
public interface IOrderService {

    /**
     * 下单：算真实价 → 可选优惠券抵扣 → 落 t_order(待处理)+明细 → 发 MQ(order.create + 超时监控) → 返回订单号。
     * 消息走事务性发件箱（本地消息表 + 定时重发），业务成功则消息必达。
     *
     * @return {orderNo, totalAmount}
     */
    Map<String, Object> createOrder(Long uid, CreateOrderDto dto);

    /**
     * 订单详情（校验归属）：前端轮询用，看 status 从 1 → 2/3 的变化
     */
    OrderDetailVo detail(Long uid, String orderNo);

    /**
     * 我的订单分页查询（按支付状态可选过滤）
     */
    IPage<OrderListVo> pageList(Long uid, int page, int size, Integer payStatus);

    /**
     * 关闭订单并补偿：把订单支付状态置为"已关闭"，同时
     * ① 已确认扣过库存的订单 → 发 order.restock 让 shop-product 回补库存；
     * ② 用过优惠券的订单 → 发 coupon.restore 让 shop-coupon 还原优惠券。
     *
     * @param allowPaying 是否允许关闭"支付中(pay_status=1)"的订单。手动取消传 true（会先关支付宝交易），
     *                    超时自动关单传 false（只关严格未支付的）
     */
    void cancelOrder(Long orderId, boolean allowPaying);
}

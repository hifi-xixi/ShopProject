package com.ecommerce.service;

/**
 * 下单消息消费服务（下游）
 *
 * <p>由 {@code OrderMqListener} 调用：扣减库存 + 确认订单，@Transactional 保证整体原子性。</p>
 */
public interface IOrderConsumeService {

    /**
     * 处理一笔订单的库存扣减：
     * 幂等闸（status 必须=1）→ 逐条原子扣库存 → 全部成功置 status=2；
     * 任一扣减失败抛 {@link com.ecommerce.exception.BusinessException}，事务回滚不做部分扣减。
     *
     * @param orderId 订单主键 id
     */
    void deductAndConfirm(Long orderId);

    /**
     * 回补库存（订单取消/超时关单后由 {@code RestockMqListener} 调用）：
     * 幂等闸（restock_status=0 且 pay_status=3）→ 按订单明细把库存加回，并置 restock_status=1，
     * 防止消息重复投递导致重复加库存。
     *
     * @param orderId 订单主键 id
     */
    void restock(Long orderId);
}

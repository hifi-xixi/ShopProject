package com.ecommerce.ai.event;

import lombok.Getter;

/**
 * 商品变更事件：通知 AI 侧同步/删除该商品的向量
 *
 * <p><b>为什么必须用事件而不是直接调方法</b>：商品的新增/修改/上下架都在 {@code @Transactional} 里，
 * 如果在事务提交前就去同步向量，异步线程用的是另一条连接、看不到未提交的数据——
 * 新增时会被误判成「商品不存在」而删掉向量，修改时则会用旧数据重建向量。
 * 走 {@code @TransactionalEventListener(AFTER_COMMIT)} 可以保证「先提交、再同步」。</p>
 *
 * <p>用事件还有一个好处：商品服务不需要直接依赖 {@code IAiProductService}，
 * AI 能力彻底变成商品主流程的旁挂监听者。</p>
 */
@Getter
public class ProductVectorEvent {

    /** 商品 id */
    private final Long pid;

    /** true = 删除向量（下架/删除）；false = 重建向量（新增/修改/上架） */
    private final boolean delete;

    private ProductVectorEvent(Long pid, boolean delete) {
        this.pid = pid;
        this.delete = delete;
    }

    /** 新增 / 修改 / 上架后重建向量 */
    public static ProductVectorEvent sync(Long pid) {
        return new ProductVectorEvent(pid, false);
    }

    /** 下架 / 删除后移除向量 */
    public static ProductVectorEvent remove(Long pid) {
        return new ProductVectorEvent(pid, true);
    }
}

package com.ecommerce.service;

/**
 * ES 商品索引维护
 *
 * <p>商品与 ES 索引的一致性维护入口：全量同步（手动/启动时）、单条增量（新增/改商品）、删除（下架/删除商品）。
 * 任何对 ES 的写操作都不能影响主流程，失败只记日志，靠下次全量/单条重试兜底。</p>
 */
public interface IProductIndexService {

    /** 索引不存在则创建（幂等） */
    void ensureIndex();

    /** 把数据库「上架」商品全量灌入 ES（先全量覆盖，幂等），返回同步条数 */
    int syncAll();

    /** 单条增量同步：商品上架写入，下架/不存在则删文档 */
    void syncOne(Long pid);

    /** 删除单个商品文档 */
    void delete(Long pid);

    /** 索引是否为空（用于启动时决定要不要自动全量同步） */
    boolean isIndexEmpty();
}

package com.ecommerce.ai.service;

import com.ecommerce.ai.vo.AiProductDraftVo;
import com.ecommerce.vo.ProductVo;

import java.util.List;

/**
 * 商品的 AI 能力：图片生成详情 + 语义向量化 + 智能推荐
 */
public interface IAiProductService {

    /**
     * 根据商品图片生成商品详情草稿
     *
     * @param img 图片，七牛 key 或完整 URL 都可以
     * @return 供商家确认/修改的草稿
     */
    AiProductDraftVo generateDraftFromImage(String img);

    /**
     * 把商品写入向量库（异步，失败只记日志）
     *
     * <p>商品上架/修改后调用。内部自行吞掉所有异常——向量化失败最多是推荐少一个商品，
     * 绝不能让「新增商品」这个主流程失败。首次调用还可能要下载向量模型，耗时以分钟计，
     * 所以在独立线程池里跑，不阻塞商品接口响应。</p>
     */
    void syncVector(Long pid);

    /**
     * 删除商品的向量（商品下架/删除时调用，同样异步且吞异常）
     */
    void deleteVector(Long pid);

    /**
     * 全量重建向量库（把数据库里所有上架商品重新向量化）
     *
     * <p>同步执行，返回处理的商品条数。用于存量商品回填或索引损坏后重建。</p>
     */
    int reindexAll();

    /**
     * 相似商品推荐：以某商品的语义向量做 kNN 召回，排除它自己
     *
     * @param size 返回条数，null 用配置默认值
     */
    List<ProductVo> recommend(Long pid, Integer size);

    /**
     * 按语义检索商品（智能客服的 RAG 用：先召回相关商品，再让模型据此回答）
     *
     * @return 命中的商品，按相似度倒序
     */
    List<ProductVo> semanticSearch(String query, int topK);
}

package com.ecommerce.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ecommerce.dto.CreateProductDto;
import com.ecommerce.vo.ProductDetailVo;
import com.ecommerce.vo.ProductSearchVo;
import com.ecommerce.vo.ProductVo;

/**
 * 商品服务：录入 / 首页分页(热点) / ES 搜索 / 详情
 */
public interface IProductService {

    /** 新增商品（SPU + SKU 列表），事务；保存成功后增量同步 ES 索引（失败不影响主流程） */
    void add(CreateProductDto dto);

    /**
     * 商品分页：优先读 redis 热点 zset(product:hot) 按热度倒序；热点没数据（首次/刚启动）
     * 时回退数据库 order by sales, rating。
     * <ul>
     *   <li>带关键词：走 ES 全文搜索（自动降级 DB LIKE）；</li>
     *   <li>只带类目：直接走数据库（分类浏览不参与热度/相关度排序）；</li>
     *   <li>无过滤：热点 zset 优先。</li>
     * </ul>
     *
     * @param categoryId 类目id，可选
     * @param keyword    关键词（匹配名称/副标题/品牌/类目/详情），可选
     */
    IPage<ProductVo> page(int page, int size, Long categoryId, String keyword);

    /**
     * ES 全文搜索（公开接口 /search）：
     * 多字段匹配（名称/副标题/品牌/类目/详情）+ 命中高亮 + 类目过滤 + 排序 + 分页。
     * ES 不可用时自动降级数据库 LIKE 搜索（无高亮）。
     *
     * @param sort 排序：default（相关度）/ salesDesc / priceAsc / priceDesc / ratingDesc
     */
    IPage<ProductSearchVo> search(int page, int size, Long categoryId, String keyword, String sort);

    /** 商品详情（SPU + SKU），顺便记录 UV/PV 用于热点计算 */
    ProductDetailVo detail(Long pid, String clientId);
}

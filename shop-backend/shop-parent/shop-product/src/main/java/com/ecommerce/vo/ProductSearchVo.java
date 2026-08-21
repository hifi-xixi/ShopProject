package com.ecommerce.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * ES 搜索结果项（在 {@link ProductVo} 基础上叠加命中高亮字段）
 *
 * <p>高亮片段里带 {@code <em>} 标签，前端可用 v-html 渲染出"命中关键词标红"的效果；
 * 没有命中高亮（如过滤/降级场景）时高亮字段为空，前端回退显示原文。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductSearchVo extends ProductVo {

    /** 高亮后的商品名称（含 em 标签），未命中时为 null */
    private String highlightPname;

    /** 高亮后的副标题，未命中时为 null */
    private String highlightSubName;
}

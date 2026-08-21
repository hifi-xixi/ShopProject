package com.ecommerce.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 商品详情页的单个 SKU（规格组合 + 真实价格 + 库存）
 */
@Data
public class SkuVo {

    /** SKU id */
    private Long psid;

    /** 规格组合 JSON 文本 */
    private String attrs;

    /** 真实价格 */
    private BigDecimal price;

    /** 库存 */
    private Integer stock;
}

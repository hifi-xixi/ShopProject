package com.ecommerce.vo;

import lombok.Data;

import java.util.List;

/**
 * 商品详情（SPU 信息 + SKU 规格列表）
 */
@Data
public class ProductDetailVo {

    /** SPU 基本信息 */
    private ProductVo product;

    /** 该商品的所有规格(SKU) */
    private List<SkuVo> skus;
}

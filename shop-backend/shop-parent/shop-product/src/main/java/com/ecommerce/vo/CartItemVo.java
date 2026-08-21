package com.ecommerce.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 购物车单项（联查 SKU + SPU 后的展示结果）
 */
@Data
public class CartItemVo {

    /** 购物车条目 id，这里直接用 SKU id（redis hash 的 field） */
    private Long id;

    /** SKU id */
    private Long psid;

    /** 所属商品SPU id（用于跳详情页） */
    private Long productId;

    /** 商品名称 */
    private String productName;

    /** 商品图片 */
    private String productImg;

    /** 规格文案，如 "颜色:红 配置:低配" */
    private String attrsText;

    /** 单价（SKU 真实价格） */
    private BigDecimal price;

    /** 数量 */
    private Integer cnt;

    /** 是否勾选结算：0 否 1 是 */
    private Integer selected;

    /** 小计 = price * cnt */
    private BigDecimal subtotal;
}

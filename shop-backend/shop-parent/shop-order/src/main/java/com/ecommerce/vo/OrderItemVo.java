package com.ecommerce.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 订单明细展示 VO
 */
@Data
public class OrderItemVo {

    /** SKU id */
    private Long psid;

    /** 商品名称 */
    private String productName;

    /** 商品图片 */
    private String productImg;

    /** 规格文案 */
    private String attrsText;

    /** 成交单价 */
    private BigDecimal price;

    /** 数量 */
    private Integer cnt;

    /** 小计 */
    private BigDecimal subtotal;
}

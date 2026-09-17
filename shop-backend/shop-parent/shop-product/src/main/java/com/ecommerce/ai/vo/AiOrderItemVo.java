package com.ecommerce.ai.vo;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 订单中的商品明细（智能客服查订单用）
 */
@Data
@NoArgsConstructor
public class AiOrderItemVo {

    /** 商品名称 */
    private String productName;

    /** 规格文案（如「颜色:红;尺码:42」） */
    private String attrsText;

    /** 成交单价 */
    private BigDecimal price;

    /** 数量 */
    private Integer cnt;

    /** 小计 */
    private BigDecimal subtotal;
}

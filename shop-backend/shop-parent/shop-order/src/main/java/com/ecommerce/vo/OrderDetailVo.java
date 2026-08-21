package com.ecommerce.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 订单详情展示 VO
 *
 * <p>status 会从 1(待处理) → 2(已确认) / 3(下单失败) 变化，
 * 前端轮询这个接口就能看到"异步扣库存"的过程。</p>
 */
@Data
public class OrderDetailVo {

    /** 订单号 */
    private String orderNo;

    /** 状态：1 待处理 2 已确认 3 下单失败 */
    private Integer status;

    /** 状态文案 */
    private String statusText;

    /** 支付状态：0 未支付 1 支付中 2 已支付 3 已关闭 */
    private Integer payStatus;

    /** 支付状态文案 */
    private String payStatusText;

    /** 订单总金额 */
    private BigDecimal totalAmount;

    /** 优惠券抵扣金额 */
    private BigDecimal discountAmount;

    /** 收货人（快照） */
    private String receiverName;

    /** 收货电话（快照） */
    private String receiverPhone;

    /** 完整收货地址（快照） */
    private String receiverAddress;

    /** 商品明细 */
    private List<OrderItemVo> items;
}

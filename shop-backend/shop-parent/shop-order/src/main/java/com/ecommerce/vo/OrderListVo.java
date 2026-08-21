package com.ecommerce.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * "我的订单"列表展示对象
 *
 * <p>包含订单头信息 + 商品项明细，前端一页直接渲染，不需要再逐个请求详情。</p>
 */
@Data
public class OrderListVo {

    /** 订单主键 */
    private Long id;

    /** 订单号 */
    private String orderNo;

    /** 实付金额（含优惠券抵扣后的最终金额） */
    private BigDecimal totalAmount;

    /** 优惠券抵扣金额 */
    private BigDecimal discountAmount;

    /** 订单状态：1 待处理 2 已确认 3 下单失败 */
    private Integer status;

    private String statusText;

    /** 支付状态：0 未支付 1 支付中 2 已支付 3 已关闭 */
    private Integer payStatus;

    private String payStatusText;

    /** 下单时间 */
    private Date createTime;

    /** 商品项明细 */
    private List<OrderItemVo> items;
}

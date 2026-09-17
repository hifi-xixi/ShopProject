package com.ecommerce.ai.vo;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * 订单信息（智能客服查订单用）
 *
 * <p>刻意不复用 shop-order 的 {@code OrderListVo}：微服务之间共享 VO 会造成模块间强耦合，
 * shop-product 编译时并不依赖 shop-order。这里只声明客服回答真正需要的字段，
 * 反序列化时多余字段由 Jackson 自动忽略（Spring Boot 默认关闭 FAIL_ON_UNKNOWN_PROPERTIES）。</p>
 *
 * <p>这个类同时承接订单服务的「列表」与「详情」两个接口：列表没有收货人相关字段（为 null），
 * 详情没有商品项以外的差异，字段合并成一个即可，不必维护两个近乎相同的 DTO。</p>
 */
@Data
@NoArgsConstructor
public class AiOrderVo {

    /** 订单号 */
    private String orderNo;

    /** 订单状态：1 待处理 2 已确认 3 下单失败 */
    private Integer status;

    /** 订单状态文案 */
    private String statusText;

    /** 支付状态：0 未支付 1 支付中 2 已支付 3 已关闭 */
    private Integer payStatus;

    /** 支付状态文案 */
    private String payStatusText;

    /** 订单总金额（券后实付） */
    private BigDecimal totalAmount;

    /** 优惠券抵扣金额 */
    private BigDecimal discountAmount;

    /** 收货人姓名（仅订单详情接口有值） */
    private String receiverName;

    /** 收货地址（仅订单详情接口有值） */
    private String receiverAddress;

    /**
     * 下单时间。
     * 用 Date 而不是 String：订单服务可能把它序列化成时间戳数字或 ISO 字符串，
     * Jackson 对 Date 两种都能吃，对 String 则要看具体配置，容易踩坑。
     * 给模型看的时候再由工具方法格式化成可读文本。
     */
    private Date createTime;

    /** 商品明细 */
    private List<AiOrderItemVo> items;
}

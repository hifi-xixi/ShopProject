package com.ecommerce.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 秒杀订单展示对象
 *
 * <p>状态文案（statusText）由服务端填充。</p>
 */
@Data
public class KillOrderVo {

    private Long orderId;

    private Long activityId;

    private Integer productCount;

    private Long userId;

    /** 实付金额 */
    private BigDecimal totalPrice;

    /** 优惠抵扣金额 */
    private BigDecimal discount;

    /** 订单状态：0 待支付 1 已支付 2 已关闭 3 已取消 */
    private Integer orderStatus;

    private String statusText;

    private String receiveName;

    private String receivePhone;

    private String receiveAddress;

    private Date createTime;
}

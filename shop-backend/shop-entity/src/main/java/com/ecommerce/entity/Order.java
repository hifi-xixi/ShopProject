package com.ecommerce.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 订单实体，对应表 t_order
 *
 * <p>下单时先落一条「待处理」订单，真正的库存扣减由 MQ 消费端异步完成。
 * 收货人信息是下单时刻的快照（省市区+详细地址拼好的文本），地址后续修改不影响历史订单。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_order")
public class Order {

    /** 主键，自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 订单号（对外展示/查询用） */
    private String orderNo;

    /** 下单用户 id（来自网关注入的 userId 头） */
    private Long uid;

    /** 收货地址 id */
    private Long addressId;

    /** 收货人姓名（快照） */
    private String receiverName;

    /** 收货人电话（快照） */
    private String receiverPhone;

    /** 完整收货地址（快照） */
    private String receiverAddress;

    /** 订单总金额 */
    private BigDecimal totalAmount;

    /** 状态：1 待处理 2 已确认（库存扣减完成） 3 下单失败（库存不足等） */
    private Integer status;

    /** 支付状态：0 未支付 1 支付中 2 已支付 3 已关闭 */
    private Integer payStatus;

    /** 支付宝交易号（异步通知/主动查询写入，用于对账） */
    private String tradeNo;

    /** 支付完成时间 */
    private Date payTime;

    /** 下单使用的用户券 id（t_user_coupon.id），null = 未用券 */
    private Long couponId;

    /** 优惠券抵扣金额 */
    private BigDecimal discountAmount;

    /** 库存回补标记：0 未回补 1 已回补（订单取消后回补库存的幂等标记，防止重复加库存） */
    private Integer restockStatus;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;

    private String yl1;
    private String yl2;
}

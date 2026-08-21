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
 * 秒杀订单实体，对应表 t_kill_order
 *
 * <p>秒杀订单与普通订单分表：秒杀只支持单商品购买，且与普通购买互不影响。
 * 同一用户同一活动只能购买一次（t_kill_order 上有 (activity_id, user_id) 唯一索引兜底）。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_kill_order")
public class KillOrder {

    /** 订单 id（自增，即对外展示的秒杀订单号） */
    @TableId(type = IdType.AUTO)
    private Long orderId;

    /** 秒杀活动 id */
    private Long activityId;

    /** 购买数量 */
    private Integer productCount;

    /** 下单用户 id（来自网关注入的 userId 头） */
    private Long userId;

    /** 实付金额 */
    private BigDecimal totalPrice;

    /** 优惠抵扣金额 */
    private BigDecimal discount;

    /** 订单状态：0 待支付 1 已支付 2 已关闭 3 已取消 */
    private Integer orderStatus;

    /** 支付类型（预留：1 支付宝 2 微信） */
    private Integer payType;

    /** 支付流水号（预留） */
    private String payNo;

    /** 收货人姓名（快照） */
    private String receiveName;

    /** 收货人电话（快照） */
    private String receivePhone;

    /** 完整收货地址（快照） */
    private String receiveAddress;

    /** 使用的用户券 id（t_user_coupon.id，预留，null = 未用券） */
    private Long couponId;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;

    private String yl1;
    private String yl2;
}

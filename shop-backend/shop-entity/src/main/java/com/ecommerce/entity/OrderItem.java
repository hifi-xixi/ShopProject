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
 * 订单明细实体，对应表 t_order_item
 *
 * <p>下单时对商品名称/图片/规格/单价做快照，之后商品改了不影响历史订单展示。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_order_item")
public class OrderItem {

    /** 主键，自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属订单 id */
    private Long orderId;

    /** SKU id（扣库存用） */
    private Long psid;

    /** 商品 SPU id */
    private Long productId;

    /** 商品名称（快照） */
    private String productName;

    /** 商品图片（快照） */
    private String productImg;

    /** 规格文案，如 "颜色:曜石黑 内存:8+128G"（快照） */
    private String attrsText;

    /** 成交单价（快照） */
    private BigDecimal price;

    /** 数量 */
    private Integer cnt;

    /** 小计 = price * cnt */
    private BigDecimal subtotal;

    /** 创建时间 */
    private Date createTime;

    private String yl1;
}

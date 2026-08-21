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
 * 商品 SPU 实体，对应表 t_product
 *
 * <p>SPU 是商品基本信息（不含规格），规格和真实价格/库存放在 {@link ProductStock}(SKU)。
 * price 存的是底价（最低 SKU 价），详情页按 SKU 展示真实价格。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_product")
public class Product {

    /** 商品id，自增 */
    @TableId(type = IdType.AUTO)
    private Long pid;

    /** 商品名称 */
    private String pname;

    /** 副标题/卖点 */
    private String subName;

    /** 商铺id（暂时无商铺系统，默认0） */
    private Long storeId;

    /** 品牌 */
    private String brandName;

    /** 类目id（叶子类目） */
    private Long categoryId;

    /** 类目名称（冗余设计，免联表） */
    private String categoryName;

    /** 底价（最低SKU价） */
    private BigDecimal price;

    /** 商品图片（七牛key 或 完整URL） */
    private String img;

    /** 商品详情（可AI生成） */
    private String detail;

    /** 销量 */
    private Integer sales;

    /** 评分 0.0~5.0 */
    private BigDecimal rating;

    /** 状态：1 上架 2 下架 */
    private Integer status;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;

    private String yl1;
    private String yl2;
}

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
 * 商品 SKU 实体，对应表 t_product_stock
 *
 * <p>SKU 是具体规格的库存/价格。attrs 存 JSON 文本，如 {"颜色":"红色","配置":"低配"}，
 * 前端按规格组合勾选后，用它查对应 SKU 的真实价格和库存。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_product_stock")
public class ProductStock {

    /** SKU id，自增 */
    @TableId(type = IdType.AUTO)
    private Long psid;

    /** 所属商品SPU id */
    private Long productId;

    /** 库存量 */
    private Integer stock;

    /** 真实价格 */
    private BigDecimal price;

    /** 规格组合 JSON 文本 */
    private String attrs;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;

    private String yl1;
    private String yl2;
}

package com.ecommerce.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 商品列表项（SPU 基本信息，首页/搜索用）
 */
@Data
public class ProductVo {

    /** 商品id */
    private Long pid;

    /** 商品名称 */
    private String pname;

    /** 副标题 */
    private String subName;

    /** 品牌 */
    private String brandName;

    /** 类目名称 */
    private String categoryName;

    /** 底价 */
    private BigDecimal price;

    /** 商品图片 */
    private String img;

    /** 销量 */
    private Integer sales;

    /** 评分 */
    private BigDecimal rating;
}

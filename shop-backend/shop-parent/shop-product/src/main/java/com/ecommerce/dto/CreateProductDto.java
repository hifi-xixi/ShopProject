package com.ecommerce.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 新增商品入参（SPU + SKU 列表）
 *
 * <p>由商家在后台一次性提交商品基本信息和它的所有规格(SKU)。
 * 目前没有商家系统，接口先提供出来，数据也可以直接用 SQL 测试数据插入。</p>
 */
@Data
public class CreateProductDto {

    /** 商品名称 */
    @NotBlank(message = "商品名称不能为空")
    private String pname;

    /** 副标题/卖点 */
    private String subName;

    /** 品牌 */
    private String brandName;

    /** 类目id（叶子类目） */
    @NotNull(message = "请选择商品类目")
    private Long categoryId;

    /** 底价 */
    @NotNull(message = "请填写商品价格")
    private BigDecimal price;

    /** 商品图片（七牛key 或 完整URL） */
    private String img;

    /** 商品详情（AI生成） */
    private String detail;

    /** 状态：1 上架 2 下架（默认上架） */
    private Integer status;

    /** 规格(SKU)列表 */
    @NotEmpty(message = "至少需要一个规格")
    @Valid
    private List<StockItemDto> skus;
}

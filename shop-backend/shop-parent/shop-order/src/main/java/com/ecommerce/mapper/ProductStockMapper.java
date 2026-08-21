package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.ProductStock;
import org.apache.ibatis.annotations.Mapper;

/**
 * 商品 SKU 只读 Mapper（下单算真实价/取规格时用）
 *
 * <p>只读 t_product_stock 取价格；扣库存的原子 SQL(decStock) 在 shop-product 里，
 * 这里不重复实现。</p>
 */
@Mapper
public interface ProductStockMapper extends BaseMapper<ProductStock> {
}

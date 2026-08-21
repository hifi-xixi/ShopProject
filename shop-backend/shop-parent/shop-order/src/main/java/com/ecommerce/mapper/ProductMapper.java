package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.Product;
import org.apache.ibatis.annotations.Mapper;

/**
 * 商品 SPU 只读 Mapper（下单算价/快照商品名时用）
 *
 * <p>订单服务与商品服务共用 shop_platform 库，这里直接查 t_product，
 * 但只做读取，不做任何写入（扣库存归 shop-product）。</p>
 */
@Mapper
public interface ProductMapper extends BaseMapper<Product> {
}

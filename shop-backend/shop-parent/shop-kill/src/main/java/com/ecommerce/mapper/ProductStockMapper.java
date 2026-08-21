package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.ProductStock;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 商品 SKU Mapper（秒杀建活动时从原库存预留秒杀库存，活动结束回补）
 */
@Mapper
public interface ProductStockMapper extends BaseMapper<ProductStock> {

    /**
     * 原子扣减库存：{@code stock >= num} 才能扣成功，返回受影响行数。
     * 并发下两个请求同时扣，只有一个 affected 大于 0，防止超卖。
     */
    int decStock(@Param("psid") Long psid, @Param("num") int num);

    /**
     * 回补库存（秒杀活动结束/取消预留）：{@code stock = stock + num}。
     */
    int incStock(@Param("psid") Long psid, @Param("num") int num);
}

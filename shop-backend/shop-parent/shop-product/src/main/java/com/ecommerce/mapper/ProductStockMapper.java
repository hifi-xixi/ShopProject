package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.ProductStock;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ProductStockMapper extends BaseMapper<ProductStock> {

    /**
     * 原子扣减库存：{@code stock >= num} 才能扣成功，返回受影响行数。
     * 并发下两个请求同时扣，只有一个 affected 大于 0，防止超卖。
     */
    int decStock(@Param("psid") Long psid, @Param("num") int num);

    /**
     * 回补库存（订单取消/超时关单后）：{@code stock = stock + num}，返回受影响行数。
     */
    int incStock(@Param("psid") Long psid, @Param("num") int num);
}

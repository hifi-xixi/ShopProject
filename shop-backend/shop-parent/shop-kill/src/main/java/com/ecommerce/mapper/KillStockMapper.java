package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.KillStock;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 秒杀库存 Mapper
 *
 * <p>手写 SQL 走 XML（防超卖用 MySQL 行级原子的条件扣减），不放注解。</p>
 */
@Mapper
public interface KillStockMapper extends BaseMapper<KillStock> {

    /**
     * 原子扣减秒杀库存：{@code stock_total >= num} 才能扣成功，返回受影响行数。
     * 并发下两个请求同时扣，只有一个 affected 大于 0，防止超卖。
     */
    int decStock(@Param("activityId") Long activityId, @Param("num") int num);

    /**
     * 回补秒杀库存（超时关单/活动结束）：{@code stock_total = stock_total + num}。
     */
    int incStock(@Param("activityId") Long activityId, @Param("num") int num);
}

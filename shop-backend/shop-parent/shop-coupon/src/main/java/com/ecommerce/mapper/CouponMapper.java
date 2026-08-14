package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.Coupon;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface CouponMapper extends BaseMapper<Coupon> {

    /**
     * 原子扣减"可发库存"：领取一张，send_count + 1。
     * <p>关键在 WHERE 条件：<code>total = -1</code>(无限) 或 <code>send_count &lt; total</code>(还有库存)。
     * MySQL 的 UPDATE 是行级原子操作，即使没有分布式锁，这条语句也能防止超发——
     * 两个并发请求同时进来，只会有一行 affected &gt; 0。</p>
     *
     * <p>SQL 统一写在 resources/mapper/CouponMapper.xml（与 UserMapper 一致，Java 里不写 SQL）。</p>
     *
     * @param cid 优惠券模板 id
     * @return 影响行数：1 = 扣减成功，0 = 已被抢完
     */
    int incrSendCount(@Param("cid") Long cid);
}

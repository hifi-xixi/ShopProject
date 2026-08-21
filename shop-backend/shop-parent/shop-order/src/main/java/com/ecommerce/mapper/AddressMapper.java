package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.Address;
import org.apache.ibatis.annotations.Mapper;

/**
 * 收货地址 Mapper（校验下单地址归属 + 做收货信息快照）
 */
@Mapper
public interface AddressMapper extends BaseMapper<Address> {
}

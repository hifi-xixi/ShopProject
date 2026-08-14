package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.Address;
import org.apache.ibatis.annotations.Mapper;

/**
 * 收货地址 Mapper
 *
 * <p>增删改查都够用 MyBatis-Plus 内置方法，唯一性/默认地址等业务逻辑在 Service 里用
 * LambdaWrapper 完成，所以这里不需要自定义 SQL。</p>
 */
@Mapper
public interface AddressMapper extends BaseMapper<Address> {
}

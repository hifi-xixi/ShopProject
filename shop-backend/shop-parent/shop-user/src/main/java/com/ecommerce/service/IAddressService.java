package com.ecommerce.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ecommerce.entity.Address;

import java.util.List;

/**
 * 收货地址服务
 *
 * <p>所有方法都要求传 uid（来自网关注入的 userId 头），
 * 防止用户操作别人的地址。</p>
 */
public interface IAddressService extends IService<Address> {

    /**
     * 当前用户的地址列表（默认地址排最前，然后按创建时间倒序）
     */
    List<Address> listByUid(Long uid);

    /**
     * 新增地址（isDefault=1 时自动把该用户其它默认地址取消）
     */
    Address add(Long uid, Address address);

    /**
     * 修改地址（只允许改自己的；isDefault=1 时自动处理默认地址唯一）
     */
    void update(Long uid, Address address);

    /**
     * 删除地址（只允许删自己的；若删的是默认地址，需要重新设一个默认）
     */
    void remove(Long uid, Long id);

    /**
     * 设为默认地址（事务：先清空该用户所有默认，再把目标设为默认）
     */
    void setDefault(Long uid, Long id);
}

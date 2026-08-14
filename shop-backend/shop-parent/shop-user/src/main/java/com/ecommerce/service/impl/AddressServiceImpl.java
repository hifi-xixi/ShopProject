package com.ecommerce.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ecommerce.entity.Address;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.AddressMapper;
import com.ecommerce.service.IAddressService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;

/**
 * 收货地址服务实现
 *
 * <p>核心业务点：<b>默认地址只能有一个</b>。
 * 无论新增/修改/设默认，只要 isDefault=1，就先清掉该用户其它默认地址，再设置目标为默认，
 * 整个过程放在同一个事务里（@Transactional），保证两步要么都成功、要么都回滚。</p>
 */
@Service
public class AddressServiceImpl extends ServiceImpl<AddressMapper, Address> implements IAddressService {

    @Override
    public List<Address> listByUid(Long uid) {
        return baseMapper.selectList(new LambdaQueryWrapper<Address>()
                .eq(Address::getUid, uid)              // 只看当前用户的
                .orderByDesc(Address::getIsDefault)    // 默认地址排最前
                .orderByDesc(Address::getCreateTime)); // 再按创建时间倒序
    }

    @Override
    @Transactional // 新增 + 可能清默认，一起成功或一起回滚
    public Address add(Long uid, Address address) {
        // 归属用户必须来自网关，不信任前端传的 uid
        address.setUid(uid);
        address.setCreateTime(new Date());
        address.setUpdateTime(new Date());

        if (Integer.valueOf(1).equals(address.getIsDefault())) {
            // 要设成默认：先把该用户其它默认地址全清掉
            clearAllDefault(uid);
        } else {
            address.setIsDefault(0);
        }

        save(address);
        return address;
    }

    @Override
    @Transactional
    public void update(Long uid, Address address) {
        // 防越权：只能改自己的地址
        Address db = getById(address.getId());
        if (db == null || !uid.equals(db.getUid())) {
            throw new BusinessException("地址不存在");
        }

        address.setUid(uid);          // 归属字段不允许被前端改
        address.setUpdateTime(new Date());

        if (Integer.valueOf(1).equals(address.getIsDefault())) {
            clearAllDefault(uid);     // 要设成默认：先清其它默认
        }
        // updateById 只更新非空字段，前端没传的字段保持原样
        updateById(address);
    }

    @Override
    @Transactional
    public void remove(Long uid, Long id) {
        // 防越权：where id=? and uid=?，删不到就说明不是自己的
        int rows = baseMapper.delete(new LambdaQueryWrapper<Address>()
                .eq(Address::getId, id)
                .eq(Address::getUid, uid));
        if (rows == 0) {
            throw new BusinessException("地址不存在");
        }
    }

    @Override
    @Transactional
    public void setDefault(Long uid, Long id) {
        // 校验地址存在且属于当前用户
        Address db = getById(id);
        if (db == null || !uid.equals(db.getUid())) {
            throw new BusinessException("地址不存在");
        }
        // 两步保证默认地址唯一：
        // ① 先把该用户所有地址的默认标记清掉
        clearAllDefault(uid);
        // ② 再把目标地址设为默认
        baseMapper.update(null, new LambdaUpdateWrapper<Address>()
                .eq(Address::getId, id)
                .eq(Address::getUid, uid)
                .set(Address::getIsDefault, 1));
    }

    /**
     * 把某个用户所有地址的默认标记都清掉
     */
    private void clearAllDefault(Long uid) {
        baseMapper.update(null, new LambdaUpdateWrapper<Address>()
                .eq(Address::getUid, uid)
                .set(Address::getIsDefault, 0));
    }
}

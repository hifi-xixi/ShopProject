package com.ecommerce.controller;

import com.ecommerce.entity.Address;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.service.IAddressService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 收货地址接口
 *
 * <p>这些接口都需要登录（不在网关白名单），网关校验 JWT 后会把真实 uid 注入到
 * <code>userId</code> 请求头。所有方法都从该头取当前用户，<b>不接受前端传 uid</b>。</p>
 *
 * <pre>
 * GET    /shop/user/address/list
 * POST   /shop/user/address/add          body: Address
 * PUT    /shop/user/address/update       body: Address（含 id）
 * DELETE /shop/user/address/delete/{id}
 * PUT    /shop/user/address/setDefault/{id}
 * </pre>
 */
@RestController
@RequestMapping("/shop/user/address")
public class AddressController {

    @Autowired
    private IAddressService addressService;

    /**
     * 从网关注入的 userId 头取当前登录用户，取不到说明没登录
     */
    private Long currentUid(Long uid) {
        if (uid == null) {
            throw new BusinessException("未登录或登录已过期");
        }
        return uid;
    }

    /**
     * 地址列表
     */
    @GetMapping("/list")
    public List<Address> list(@RequestHeader(value = "userId", required = false) Long uid) {
        return addressService.listByUid(currentUid(uid));
    }

    /**
     * 新增地址
     */
    @PostMapping("/add")
    public Address add(@RequestHeader(value = "userId", required = false) Long uid,
                       @RequestBody Address address) {
        return addressService.add(currentUid(uid), address);
    }

    /**
     * 修改地址
     */
    @PutMapping("/update")
    public String update(@RequestHeader(value = "userId", required = false) Long uid,
                         @RequestBody Address address) {
        addressService.update(currentUid(uid), address);
        return "修改成功";
    }

    /**
     * 删除地址
     */
    @DeleteMapping("/delete/{id}")
    public String delete(@RequestHeader(value = "userId", required = false) Long uid,
                         @PathVariable Long id) {
        addressService.remove(currentUid(uid), id);
        return "删除成功";
    }

    /**
     * 设为默认地址（后端保证默认地址唯一）
     */
    @PutMapping("/setDefault/{id}")
    public String setDefault(@RequestHeader(value = "userId", required = false) Long uid,
                             @PathVariable Long id) {
        addressService.setDefault(currentUid(uid), id);
        return "设置成功";
    }
}

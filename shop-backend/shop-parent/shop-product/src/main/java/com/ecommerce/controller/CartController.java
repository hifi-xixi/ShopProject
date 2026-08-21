package com.ecommerce.controller;

import com.ecommerce.exception.BusinessException;
import com.ecommerce.service.ICarService;
import com.ecommerce.util.R;
import com.ecommerce.vo.CartItemVo;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 购物车接口（全部需登录，uid 从网关注入的 userId 头取，不接受前端传 uid）
 *
 * <pre>
 * GET    /shop/car/list                购物车列表
 * POST   /shop/car/add?psid=&cnt=      加入购物车（同 SKU 累加，超库存截断）
 * PUT    /shop/car/update?id=&cnt=&selected=  改数量(cnt<=0 移除) / 勾选状态
 * PUT    /shop/car/spec?id=&psid=       换规格（同款商品的其他 SKU）
 * DELETE /shop/car/delete/{psid}       移除
 * </pre>
 */
@RestController
@RequestMapping("/shop/car")
public class CartController {

    private final ICarService carService;

    public CartController(ICarService carService) {
        this.carService = carService;
    }

    private Long currentUid(Long uid) {
        if (uid == null) {
            throw new BusinessException("未登录或登录已过期");
        }
        return uid;
    }

    /**
     * 购物车列表（redis 为空时从数据库兜底）
     */
    @GetMapping("/list")
    public R<List<CartItemVo>> list(@RequestHeader(value = "userId", required = false) Long uid) {
        return R.success(carService.list(currentUid(uid)));
    }

    /**
     * 加入购物车
     */
    @PostMapping("/add")
    public R<String> add(@RequestHeader(value = "userId", required = false) Long uid,
                         @RequestParam Long psid,
                         @RequestParam(required = false) Integer cnt) {
        carService.add(currentUid(uid), psid, cnt);
        return R.success("已加入购物车");
    }

    /**
     * 更新数量 / 勾选状态
     */
    @PutMapping("/update")
    public R<String> update(@RequestHeader(value = "userId", required = false) Long uid,
                            @RequestParam Long id,
                            @RequestParam(required = false) Integer cnt,
                            @RequestParam(required = false) Integer selected) {
        carService.update(currentUid(uid), id, cnt, selected);
        return R.success("更新成功");
    }

    /**
     * 换规格：把购物车里的一个 SKU 换成同款商品的其他 SKU（京东式"换规格"）
     */
    @PutMapping("/spec")
    public R<String> changeSpec(@RequestHeader(value = "userId", required = false) Long uid,
                                @RequestParam Long id,
                                @RequestParam Long psid) {
        carService.changeSpec(currentUid(uid), id, psid);
        return R.success("更换成功");
    }

    /**
     * 移除购物车条目（id 就是 SKU id）
     */
    @DeleteMapping("/delete/{psid}")
    public R<String> delete(@RequestHeader(value = "userId", required = false) Long uid,
                            @PathVariable Long psid) {
        carService.delete(currentUid(uid), psid);
        return R.success("删除成功");
    }
}

package com.ecommerce.controller;

import com.ecommerce.dto.CreateKillOrderDto;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.service.IKillService;
import com.ecommerce.util.R;
import com.ecommerce.vo.KillOrderVo;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 秒杀订单接口（全部需登录）
 *
 * <pre>
 * POST /shop/kill/order/create       抢购：创建秒杀订单
 * GET  /shop/kill/order/detail/{id}  查询秒杀订单
 * </pre>
 */
@RestController
@RequestMapping("/shop/kill/order")
public class KillOrderController {

    private final IKillService killService;

    public KillOrderController(IKillService killService) {
        this.killService = killService;
    }

    /**
     * 抢购：创建秒杀订单
     */
    @PostMapping("/create")
    public R<Map<String, Object>> create(@RequestHeader(value = "userId", required = false) Long uid,
                                         @Valid @RequestBody CreateKillOrderDto dto) {
        return R.success(killService.createOrder(currentUid(uid), dto));
    }

    /**
     * 查询秒杀订单
     */
    @GetMapping("/detail/{orderId}")
    public R<KillOrderVo> detail(@RequestHeader(value = "userId", required = false) Long uid,
                                 @PathVariable Long orderId) {
        return R.success(killService.detail(currentUid(uid), orderId));
    }

    private Long currentUid(Long uid) {
        if (uid == null) {
            throw new BusinessException("未登录或登录已过期");
        }
        return uid;
    }
}

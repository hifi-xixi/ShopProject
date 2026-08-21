package com.ecommerce.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ecommerce.dto.CreateOrderDto;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.service.IOrderService;
import com.ecommerce.util.R;
import com.ecommerce.vo.OrderDetailVo;
import com.ecommerce.vo.OrderListVo;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 订单接口（全部需登录，uid 从网关注入的 userId 头取）
 *
 * <pre>
 * POST /shop/order/create           提交订单（落待处理订单 + 发 MQ，立即返回订单号）
 * GET  /shop/order/detail/{orderNo} 订单详情（前端轮询看异步扣库存状态）
 * GET  /shop/order/list             我的订单分页（可按支付状态过滤）
 * </pre>
 */
@RestController
@RequestMapping("/shop/order")
public class OrderController {

    private final IOrderService orderService;

    public OrderController(IOrderService orderService) {
        this.orderService = orderService;
    }

    private Long currentUid(Long uid) {
        if (uid == null) {
            throw new BusinessException("未登录或登录已过期");
        }
        return uid;
    }

    /**
     * 提交订单
     */
    @PostMapping("/create")
    public R<Map<String, Object>> create(@RequestHeader(value = "userId", required = false) Long uid,
                                         @Valid @RequestBody CreateOrderDto dto) {
        return R.success(orderService.createOrder(currentUid(uid), dto));
    }

    /**
     * 订单详情（轮询状态用）
     */
    @GetMapping("/detail/{orderNo}")
    public R<OrderDetailVo> detail(@RequestHeader(value = "userId", required = false) Long uid,
                                   @PathVariable String orderNo) {
        return R.success(orderService.detail(currentUid(uid), orderNo));
    }

    /**
     * 我的订单分页（可选按支付状态过滤：0 未支付 2 已支付 3 已关闭）
     */
    @GetMapping("/list")
    public R<IPage<OrderListVo>> list(@RequestHeader(value = "userId", required = false) Long uid,
                                      @RequestParam(defaultValue = "1") int page,
                                      @RequestParam(defaultValue = "5") int size,
                                      @RequestParam(required = false) Integer payStatus) {
        return R.success(orderService.pageList(currentUid(uid), page, size, payStatus));
    }
}

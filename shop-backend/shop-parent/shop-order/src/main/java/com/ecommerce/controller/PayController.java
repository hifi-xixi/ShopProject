package com.ecommerce.controller;

import com.alipay.api.internal.util.AlipaySignature;
import com.ecommerce.config.AlipayProperties;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.service.IPayService;
import com.ecommerce.util.R;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Map;

/**
 * 支付宝支付接口
 *
 * <pre>
 * 需登录：POST /shop/order/pay/prepay  发起支付，返回支付宝收银台表单（前端自动提交）
 * 公开：POST /shop/order/pay/notify   支付宝异步通知（验签 + 幂等更新，返回 success/failure 纯文本）
 * 公开：GET  /shop/order/pay/return   支付完成同步回跳（验签后重定向前端结果页，仅展示）
 * 需登录：GET  /shop/order/pay/query   主动查询支付结果（前端轮询兜底）
 * 需登录：POST /shop/order/pay/close   关闭未支付订单
 * </pre>
 *
 * <p>notify/return 需要被网关白名单放行（支付宝回调不带登录态），见 shop-gateway 的 AuthGlobalFilter。</p>
 */
@RestController
@RequestMapping("/shop/order/pay")
public class PayController {

    private final IPayService payService;
    private final AlipayProperties props;

    public PayController(IPayService payService, AlipayProperties props) {
        this.payService = payService;
        this.props = props;
    }

    private Long currentUid(Long uid) {
        if (uid == null) {
            throw new BusinessException("未登录或登录已过期");
        }
        return uid;
    }

    /**
     * 发起支付：返回支付宝电脑网站支付的 form 表单 HTML。
     * 前端拿到后插入 DOM 并自动 submit，浏览器会跳到支付宝收银台。
     */
    @PostMapping("/prepay")
    public R<String> prepay(@RequestHeader(value = "userId", required = false) Long uid,
                            @RequestBody Map<String, String> body) {
        String orderNo = body.get("orderNo");
        if (orderNo == null || orderNo.isBlank()) {
            throw new BusinessException("订单号不能为空");
        }
        return R.success(payService.prepay(currentUid(uid), orderNo));
    }

    /**
     * 支付宝异步通知：返回约定好的纯文本 success / failure，不能走 R 信封。
     * 业务状态一律以本接口为准（同步回跳不可信）。
     */
    @PostMapping("/notify")
    public String notify(@RequestParam Map<String, String> params) {
        return payService.handleNotify(params);
    }

    /**
     * 支付完成同步回跳：验签通过后重定向到前端结果页（hash 路由），只做展示。
     * 真正落库靠 notify / query。
     */
    @GetMapping("/return")
    public void returnPage(@RequestParam Map<String, String> params, HttpServletResponse response) throws IOException {
        if (!props.isConfigured()) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "支付宝支付未配置");
            return;
        }
        try {
            boolean signOk = AlipaySignature.rsaCheckV1(params, props.getAlipayPublicKey(),
                    props.getCharset(), props.getSignType());
            if (!signOk) {
                response.sendError(HttpServletResponse.SC_BAD_REQUEST, "验签失败");
                return;
            }
            String orderNo = params.get("out_trade_no");
            String frontUrl = props.getFrontReturnUrl();
            response.sendRedirect(frontUrl + "/#/payResult?orderNo=" + orderNo);
        } catch (Exception e) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "支付回跳参数错误");
        }
    }

    /**
     * 主动查询支付结果（前端轮询 / 通知丢失时兜底），本地终态直接返回，非终态查支付宝。
     */
    @GetMapping("/query")
    public R<Map<String, Object>> query(@RequestHeader(value = "userId", required = false) Long uid,
                                        @RequestParam String orderNo) {
        return R.success(payService.query(currentUid(uid), orderNo));
    }

    /**
     * 关闭未支付订单（本地标记支付状态为已关闭）
     */
    @PostMapping("/close")
    public R<String> close(@RequestHeader(value = "userId", required = false) Long uid,
                           @RequestBody Map<String, String> body) {
        String orderNo = body.get("orderNo");
        if (orderNo == null || orderNo.isBlank()) {
            throw new BusinessException("订单号不能为空");
        }
        payService.close(currentUid(uid), orderNo);
        return R.success("订单已关闭");
    }
}

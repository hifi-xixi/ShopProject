package com.ecommerce.ai.feign;

import com.ecommerce.ai.vo.AiOrderPageVo;
import com.ecommerce.ai.vo.AiOrderVo;
import com.ecommerce.util.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 调用订单服务（shop-order）的 Feign 客户端
 *
 * <p>这是本项目引入的<b>第一个</b> Feign 客户端。此前服务间通信只有 RabbitMQ（异步单向），
 * 但「智能客服查订单」需要同步拿到结果才能回答用户，MQ 不适合，因此这里走同步调用。</p>
 *
 * <p><b>关于 userId 头</b>：订单服务的接口都从网关注入的 {@code userId} 头取当前用户。
 * Feign 不经过网关，所以要在这里显式把这个头传过去。uid 由客服服务从网关已校验过的
 * 请求头里取出，不来自模型，因此模型无法伪造他人身份查订单。</p>
 *
 * <p>{@code contextId} 用于区分同名服务的多个 Feign 客户端，避免 Bean 名冲突。</p>
 */
@FeignClient(name = "shop-order", path = "/shop/order", contextId = "aiOrderFeignClient")
public interface IOrderFeignClient {

    /**
     * 我的订单分页
     *
     * @param uid       当前登录用户 id（由客服服务透传，非模型提供）
     * @param payStatus 支付状态过滤，null = 全部
     */
    @GetMapping("/list")
    R<AiOrderPageVo> list(@RequestHeader("userId") Long uid,
                          @RequestParam("page") int page,
                          @RequestParam("size") int size,
                          @RequestParam(value = "payStatus", required = false) Integer payStatus);

    /**
     * 订单详情
     *
     * @param uid     当前登录用户 id
     * @param orderNo 订单号
     */
    @GetMapping("/detail/{orderNo}")
    R<AiOrderVo> detail(@RequestHeader("userId") Long uid,
                        @PathVariable("orderNo") String orderNo);
}

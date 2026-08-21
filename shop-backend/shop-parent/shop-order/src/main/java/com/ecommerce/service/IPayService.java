package com.ecommerce.service;

import java.util.Map;

/**
 * 支付宝（沙箱）支付服务
 *
 * <p>支付链路：下单拿到 orderNo → prepay 返回支付宝收银台表单（前端提交跳转）→
 * 用户在支付宝支付 → 支付宝服务器异步通知 notify（可信，以此为准）→ 前端可主动 query 兜底。
 * 同步回跳 return 只做展示，不可信。</p>
 */
public interface IPayService {

    /**
     * 发起电脑网站支付（alipay.trade.page.pay）。
     *
     * @return 支付宝返回的可自动提交的 form 表单 HTML（action 指向收银台）
     */
    String prepay(Long uid, String orderNo);

    /**
     * 处理支付宝异步通知（验签 → app_id/金额比对 → 幂等更新支付状态）。
     *
     * @return 支付宝约定的纯文本 success / failure
     */
    String handleNotify(Map<String, String> params);

    /**
     * 主动查询支付结果（防止异步通知丢失的兜底），并同步本地支付状态。
     *
     * @return {orderNo, payStatus, payStatusText}
     */
    Map<String, Object> query(Long uid, String orderNo);

    /** 关闭未支付订单（本地标记支付状态为已关闭） */
    void close(Long uid, String orderNo);

    /**
     * 定时对账：扫描卡在"支付中"超过宽限期的订单，主动调支付宝 alipay.trade.query
     * 对账并按真实交易状态落库（已支付 / 关单+补偿），防止"扣款成功但本地未更新"。
     * 由 {@code PayStatusReconcileTask} 定时触发。
     */
    void reconcilePayingOrders();
}

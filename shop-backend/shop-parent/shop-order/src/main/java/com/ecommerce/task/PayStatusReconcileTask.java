package com.ecommerce.task;

import com.ecommerce.service.IPayService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 支付状态对账补偿定时任务
 *
 * <p>异步通知（notify）是主路径、前端 /pay/query 是兜底，但两者都可能失败：
 * 通知 URL 是内网地址收不到、前端回跳页面没加载……此时钱已扣、库没更，订单会一直卡在"支付中"。
 * 本任务定时触发 {@link IPayService#reconcilePayingOrders()}，扫描"支付中"超过宽限期的订单，
 * 主动调支付宝 alipay.trade.query 对账，按真实交易状态落库，杜绝"扣款成功但订单不更新"。</p>
 */
@Slf4j
@Component
public class PayStatusReconcileTask {

    private final IPayService payService;

    public PayStatusReconcileTask(IPayService payService) {
        this.payService = payService;
    }

    /**
     * 每分钟跑一次：扫描 + 主动查询，正常无卡单时开销可忽略
     */
    @Scheduled(fixedDelay = 60_000)
    public void reconcile() {
        try {
            payService.reconcilePayingOrders();
        } catch (Exception e) {
            log.error("支付对账任务异常", e);
        }
    }
}

package com.ecommerce.ai.listener;

import com.ecommerce.ai.event.ProductVectorEvent;
import com.ecommerce.ai.service.IAiProductService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 商品变更 → 向量同步的监听器
 *
 * <p>两个关键点：</p>
 * <ol>
 *   <li>{@code AFTER_COMMIT}：等商品事务真正提交后才读库同步，避免读到未提交的数据
 *       （否则新增商品会被误判为「不存在」而删掉向量，修改商品会用旧值重建向量）。</li>
 *   <li>{@code @Async}：向量化要下载模型、调外部接口、连 ES，耗时不确定，
 *       必须挪到独立线程池，不能拖慢商品接口的响应，也不能占着商品事务的连接。</li>
 * </ol>
 *
 * <p>{@code fallbackExecution = true}：万一将来有人在非事务上下文里发布事件，
 * 也照常执行，不会因为「不在事务里」被静默丢弃。</p>
 */
@Slf4j
@Component
public class ProductVectorSyncListener {

    private final IAiProductService aiProductService;

    public ProductVectorSyncListener(IAiProductService aiProductService) {
        this.aiProductService = aiProductService;
    }

    @Async("aiTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onProductChanged(ProductVectorEvent event) {
        try {
            if (event.isDelete()) {
                aiProductService.deleteVector(event.getPid());
            } else {
                aiProductService.syncVector(event.getPid());
            }
        } catch (Exception e) {
            // 双保险：service 内部已经吞了异常，这里再兜一层，
            // 确保向量同步永远不会把异常抛回事件发布方（即商品主流程）
            log.error("商品向量同步事件处理失败 pid=" + event.getPid()
                    + " delete=" + event.isDelete() + "（不影响商品主流程，可调用 /ai/reindex 兜底）", e);
        }
    }
}

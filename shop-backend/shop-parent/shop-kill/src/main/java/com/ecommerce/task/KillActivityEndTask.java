package com.ecommerce.task;

import com.ecommerce.service.IKillActivityService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 秒杀活动结束定时任务
 *
 * <p>每分钟扫一次：活动结束时间已过的，状态 0/1→2，剩余秒杀库存回补原 SKU，
 * 并清理 Redis 预热 key（或让其自然过期）。</p>
 */
@Slf4j
@Component
public class KillActivityEndTask {

    private final IKillActivityService activityService;

    public KillActivityEndTask(IKillActivityService activityService) {
        this.activityService = activityService;
    }

    @Scheduled(fixedDelay = 60_000)
    public void endExpired() {
        try {
            activityService.endExpiredActivities();
        } catch (Exception e) {
            log.error("秒杀活动结束任务异常", e);
        }
    }
}

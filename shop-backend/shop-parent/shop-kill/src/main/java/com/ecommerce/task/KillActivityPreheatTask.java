package com.ecommerce.task;

import com.ecommerce.service.IKillActivityService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 秒杀活动预热定时任务
 *
 * <p>每 15 秒扫一次：活动到开始时间后把状态 0→1，并把秒杀库存写入 Redis
 * （幂等，key 已存在则跳过），供抢购 Lua 原子扣减，避免抢购时直连数据库。</p>
 */
@Slf4j
@Component
public class KillActivityPreheatTask {

    private final IKillActivityService activityService;

    public KillActivityPreheatTask(IKillActivityService activityService) {
        this.activityService = activityService;
    }

    @Scheduled(fixedDelay = 15_000)
    public void preheat() {
        try {
            activityService.preheatDueActivities();
        } catch (Exception e) {
            log.error("秒杀活动预热任务异常", e);
        }
    }
}

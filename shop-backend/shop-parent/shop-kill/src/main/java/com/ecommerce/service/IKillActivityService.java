package com.ecommerce.service;

import com.ecommerce.dto.CreateKillActivityDto;
import com.ecommerce.vo.KillActivityVo;

import java.util.List;

/**
 * 秒杀活动服务
 */
public interface IKillActivityService {

    /**
     * 创建秒杀活动：校验原 SKU 库存并从原库存预留秒杀库存，落活动 + 秒杀库存表。
     *
     * @return 活动 id
     */
    Long add(CreateKillActivityDto dto);

    /**
     * 秒杀活动列表（公开浏览，按开始时间倒序）
     */
    List<KillActivityVo> list();

    /**
     * 预热到期的活动：状态 0→1，并把秒杀库存写入 Redis（幂等，已存在则跳过）。
     * 由 {@code KillActivityPreheatTask} 定时触发。
     */
    void preheatDueActivities();

    /**
     * 结束已过期的活动：状态 0/1→2，剩余秒杀库存回补原 SKU。
     * 由 {@code KillActivityEndTask} 定时触发。
     */
    void endExpiredActivities();
}

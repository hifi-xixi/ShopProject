package com.ecommerce.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.date.DateUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.ecommerce.dto.CreateKillActivityDto;
import com.ecommerce.entity.KillActivity;
import com.ecommerce.entity.KillStock;
import com.ecommerce.entity.ProductStock;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.KillActivityMapper;
import com.ecommerce.mapper.KillStockMapper;
import com.ecommerce.mapper.ProductStockMapper;
import com.ecommerce.service.IKillActivityService;
import com.ecommerce.vo.KillActivityVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 秒杀活动服务实现
 *
 * <p>建活动时从原 SKU 库存预留 kill_count 到秒杀库存；活动开始由预热任务把库存写入 Redis
 * （供 Lua 原子扣减）；活动结束把剩余秒杀库存回补原 SKU。</p>
 */
@Slf4j
@Service
public class KillActivityServiceImpl implements IKillActivityService {

    /** Redis 库存 key 的 TTL 缓冲：活动剩余时长 + 1 小时 */
    private static final long TTL_BUFFER_MS = 60 * 60 * 1000L;

    private final KillActivityMapper activityMapper;
    private final KillStockMapper stockMapper;
    private final ProductStockMapper productStockMapper;
    private final StringRedisTemplate redisTemplate;

    public KillActivityServiceImpl(KillActivityMapper activityMapper,
                                   KillStockMapper stockMapper,
                                   ProductStockMapper productStockMapper,
                                   StringRedisTemplate redisTemplate) {
        this.activityMapper = activityMapper;
        this.stockMapper = stockMapper;
        this.productStockMapper = productStockMapper;
        this.redisTemplate = redisTemplate;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long add(CreateKillActivityDto dto) {
        Date now = new Date();
        Date start = DateUtil.parse(dto.getStartTime());
        Date end = DateUtil.parse(dto.getEndTime());
        if (!end.after(start)) {
            throw new BusinessException("活动结束时间必须晚于开始时间");
        }

        // 校验原 SKU 存在且库存足够，并从原库存预留秒杀库存
        ProductStock sku = productStockMapper.selectById(dto.getProductStockId());
        if (sku == null) {
            throw new BusinessException("商品规格不存在");
        }
        if (sku.getStock() == null || sku.getStock() < dto.getKillCount()) {
            throw new BusinessException("原库存不足，无法创建秒杀活动");
        }
        int rows = productStockMapper.decStock(dto.getProductStockId(), dto.getKillCount());
        if (rows == 0) {
            throw new BusinessException("原库存不足，无法创建秒杀活动");
        }

        KillActivity activity = new KillActivity();
        activity.setActivityName(dto.getActivityName());
        activity.setProductStockId(dto.getProductStockId());
        activity.setKillPrice(dto.getKillPrice());
        activity.setKillCount(dto.getKillCount());
        activity.setLimitCount(dto.getLimitCount() == null ? 1 : dto.getLimitCount());
        activity.setStartTime(start);
        activity.setEndTime(end);
        activity.setActivityStatus(0); // 未开始
        activity.setCreateTime(now);
        activity.setUpdateTime(now);
        activityMapper.insert(activity);

        KillStock stock = new KillStock();
        stock.setActivityId(activity.getActivityId());
        stock.setStockTotal(dto.getKillCount());
        stock.setCreateTime(now);
        stock.setUpdateTime(now);
        stockMapper.insert(stock);

        // 若活动已经开始，立即预热（否则等预热任务）
        if (!now.before(start)) {
            preheatStock(activity);
        }
        log.info("创建秒杀活动 id={} name={} killPrice={} count={}",
                activity.getActivityId(), dto.getActivityName(), dto.getKillPrice(), dto.getKillCount());
        return activity.getActivityId();
    }

    @Override
    public List<KillActivityVo> list() {
        HashMap
        List<KillActivity> acts = activityMapper.selectList(new LambdaQueryWrapper<KillActivity>()
                .orderByDesc(KillActivity::getStartTime)
                .last("LIMIT 50"));
        List<KillActivityVo> vos = new ArrayList<>();
        for (KillActivity a : acts) {
            KillActivityVo vo = new KillActivityVo();
            BeanUtil.copyProperties(a, vo);
            vo.setStatusText(statusText(a.getActivityStatus()));
            KillStock ks = stockMapper.selectOne(new LambdaQueryWrapper<KillStock>()
                    .eq(KillStock::getActivityId, a.getActivityId()));
            vo.setRemainingStock(ks == null ? 0 : (ks.getStockTotal() == null ? 0 : ks.getStockTotal()));
            vos.add(vo);
        }
        return vos;
    }

    @Override
    public void preheatDueActivities() {
        Date now = new Date();
        List<KillActivity> due = activityMapper.selectList(new LambdaQueryWrapper<KillActivity>()
                .in(KillActivity::getActivityStatus, 0, 1)
                .le(KillActivity::getStartTime, now)
                .gt(KillActivity::getEndTime, now));
        for (KillActivity a : due) {
            // 状态 0 → 1（开始）
            if (a.getActivityStatus() == null || a.getActivityStatus() == 0) {
                activityMapper.update(null, new LambdaUpdateWrapper<KillActivity>()
                        .eq(KillActivity::getActivityId, a.getActivityId())
                        .eq(KillActivity::getActivityStatus, 0)
                        .set(KillActivity::getActivityStatus, 1)
                        .set(KillActivity::getUpdateTime, now));
            }
            preheatStock(a);
        }
    }

    @Override
    public void endExpiredActivities() {
        List<KillActivity> expired = activityMapper.selectList(new LambdaQueryWrapper<KillActivity>()
                .in(KillActivity::getActivityStatus, 0, 1)
                .lt(KillActivity::getEndTime, new Date()));
        for (KillActivity a : expired) {
            endActivity(a);
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 把秒杀库存写入 Redis（幂等：key 已存在则跳过，它反映的是扣减后的剩余量）。
     * TTL = 活动剩余时长 + 1 小时，保证活动期内 key 不过期。
     */
    private void preheatStock(KillActivity a) {
        String key = stockKey(a.getActivityId());
        if (Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
            return;
        }
        KillStock ks = stockMapper.selectOne(new LambdaQueryWrapper<KillStock>()
                .eq(KillStock::getActivityId, a.getActivityId()));
        int remaining = ks == null ? 0 : (ks.getStockTotal() == null ? 0 : ks.getStockTotal());
        long ttlSeconds = Math.max((a.getEndTime().getTime() - System.currentTimeMillis()) / 1000
                + TTL_BUFFER_MS / 1000, 60);
        redisTemplate.opsForValue().set(key, String.valueOf(remaining), ttlSeconds, TimeUnit.SECONDS);
        log.info("秒杀活动 {} 预热库存 key={} value={} ttl={}s", a.getActivityId(), key, remaining, ttlSeconds);
    }

    /**
     * 结束单个活动：原子闸（只有 0/1 才置为 2）保证只回补一次库存。
     */
    private void endActivity(KillActivity a) {
        Date now = new Date();
        int rows = activityMapper.update(null, new LambdaUpdateWrapper<KillActivity>()
                .eq(KillActivity::getActivityId, a.getActivityId())
                .in(KillActivity::getActivityStatus, 0, 1)
                .set(KillActivity::getActivityStatus, 2)
                .set(KillActivity::getUpdateTime, now));
        if (rows == 0) {
            return;
        }
        KillStock ks = stockMapper.selectOne(new LambdaQueryWrapper<KillStock>()
                .eq(KillStock::getActivityId, a.getActivityId()));
        int remaining = ks == null ? 0 : (ks.getStockTotal() == null ? 0 : ks.getStockTotal());
        if (remaining > 0) {
            productStockMapper.incStock(a.getProductStockId(), remaining);
            stockMapper.update(null, new LambdaUpdateWrapper<KillStock>()
                    .eq(KillStock::getActivityId, a.getActivityId())
                    .set(KillStock::getStockTotal, 0)
                    .set(KillStock::getUpdateTime, now));
            log.info("秒杀活动 {} 结束，回补原 SKU {} 库存 {}", a.getActivityId(), a.getProductStockId(), remaining);
        }
        redisTemplate.delete(stockKey(a.getActivityId()));
    }

    private String stockKey(Long activityId) {
        return "kill:stock:" + activityId;
    }

    private String statusText(Integer status) {
        if (status == null) return "未知";
        return switch (status) {
            case 0 -> "未开始";
            case 1 -> "进行中";
            case 2 -> "已结束";
            case 3 -> "已完结";
            default -> "未知";
        };
    }
}

package com.ecommerce.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecommerce.entity.Car;
import com.ecommerce.mapper.CarMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.Map;
import java.util.Set;

/**
 * 购物车同步定时任务
 *
 * <p>购物车读写以 redis 为主，本任务每分钟把 redis hash(car:{uid}) 全量同步到 t_car：
 * 先删该用户的旧记录，再按当前缓存插入，保证数据库与 redis 一致，避免缓存丢失后购物车为空。
 * 单个用户失败不影响其它用户。</p>
 */
@Slf4j
@Component
public class CartSyncTask {

    private final StringRedisTemplate redisTemplate;
    private final CarMapper carMapper;
    private final ObjectMapper objectMapper;

    public CartSyncTask(StringRedisTemplate redisTemplate, CarMapper carMapper, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.carMapper = carMapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 每分钟同步一次
     */
    @Scheduled(fixedRate = 60000)
    public void sync() {
        Set<String> keys;
        try {
            keys = redisTemplate.keys("car:*");
        } catch (Exception e) {
            log.error("扫描购物车缓存失败", e);
            return;
        }
        if (keys == null || keys.isEmpty()) {
            return;
        }

        for (String key : keys) {
            try {
                Long uid = Long.valueOf(key.substring("car:".length()));
                // 先删旧数据，再按缓存全量插入（缓存里已删的条目这里自然消失）
                carMapper.delete(new LambdaQueryWrapper<Car>().eq(Car::getUserId, uid));

                Map<Object, Object> entries = redisTemplate.opsForHash().entries(key);
                Date now = new Date();
                for (Object v : entries.values()) {
                    Car row = objectMapper.readValue(v.toString(), Car.class);
                    row.setUserId(uid);
                    row.setId(null);
                    row.setCreateTime(now);
                    row.setUpdateTime(now);
                    carMapper.insert(row);
                }
            } catch (Exception e) {
                // 单个用户失败不拖垮整体，记日志继续
                log.error("同步购物车失败 key={}", key, e);
            }
        }
    }
}

package com.ecommerce.task;

import com.ecommerce.entity.Product;
import com.ecommerce.mapper.ProductMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 商品热点计算定时任务
 *
 * <p>热度规则：{@code 0.3*销量 + 0.6*UV + 0.2*PV + 0.3*评分}（销量、评分来自数据库，
 * UV/PV 来自 redis：详情页访问时 UV 记 HyperLogLog、PV 记自增）。</p>
 *
 * <ul>
 *   <li>每分钟一次：把所有上架商品的热度写入 zset(product:hot)，首页分页按热度倒序读它。</li>
 *   <li>每天 00:00：清空 UV/PV 缓存，为新一天重新累计做准备。</li>
 * </ul>
 */
@Slf4j
@Component
public class HotProductTask {

    private final ProductMapper productMapper;
    private final StringRedisTemplate redisTemplate;

    public HotProductTask(ProductMapper productMapper, StringRedisTemplate redisTemplate) {
        this.productMapper = productMapper;
        this.redisTemplate = redisTemplate;
    }

    /**
     * 每分钟把全部上架商品按热度写进 zset
     */
    @Scheduled(fixedRate = 60000)
    public void computeHot() {
        try {
            List<Product> products = productMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Product>()
                            .eq(Product::getStatus, 1));

            int cnt = 0;
            for (Product p : products) {
                long pid = p.getPid();

                long uv = redisTemplate.opsForHyperLogLog().size("product:uv:" + pid);
                Object pvObj = redisTemplate.opsForValue().get("product:pv:" + pid);
                long pv = pvObj == null ? 0 : Long.parseLong(pvObj.toString());

                double sales = p.getSales() == null ? 0 : p.getSales();
                double rating = p.getRating() == null ? 5.0 : p.getRating().doubleValue();

                double score = 0.3 * sales + 0.6 * uv + 0.2 * pv + 0.3 * rating;
                redisTemplate.opsForZSet().add("product:hot", String.valueOf(pid), score);
                cnt++;
            }
            log.info("热点计算完成，共 {} 个商品", cnt);
        } catch (Exception e) {
            log.error("热点计算失败", e);
        }
    }

    /**
     * 每天 00:00 清空 UV/PV 统计，重新累计
     */
    @Scheduled(cron = "0 0 0 * * *")
    public void resetDaily() {
        try {
            Set<String> keys = redisTemplate.keys("product:uv:*");
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
            Set<String> pvKeys = redisTemplate.keys("product:pv:*");
            if (pvKeys != null && !pvKeys.isEmpty()) {
                redisTemplate.delete(pvKeys);
            }
            log.info("每日 UV/PV 统计已清空");
        } catch (Exception e) {
            log.error("重置 UV/PV 失败", e);
        }
    }
}

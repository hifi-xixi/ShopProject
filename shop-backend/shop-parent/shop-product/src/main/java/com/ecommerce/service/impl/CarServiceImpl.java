package com.ecommerce.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecommerce.entity.Car;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductStock;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.CarMapper;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.mapper.ProductStockMapper;
import com.ecommerce.service.ICarService;
import com.ecommerce.vo.CartItemVo;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 购物车服务实现
 *
 * <p>读写主路径走 redis hash（key=car:{uid}，field=psid，value=json 存 psid/cnt/selected），
 * 交互快；{@code CartSyncTask} 定时把 redis 同步到 t_car 兜底，防止数据丢失。
 * 列表读取时如果 redis 里没有（比如服务刚重启），从 t_car 加载并回填。</p>
 */
@Slf4j
@Service
public class CarServiceImpl implements ICarService {

    private final StringRedisTemplate redisTemplate;
    private final CarMapper carMapper;
    private final ProductStockMapper stockMapper;
    private final ProductMapper productMapper;
    private final ObjectMapper objectMapper;

    public CarServiceImpl(StringRedisTemplate redisTemplate,
                          CarMapper carMapper,
                          ProductStockMapper stockMapper,
                          ProductMapper productMapper,
                          ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.carMapper = carMapper;
        this.stockMapper = stockMapper;
        this.productMapper = productMapper;
        this.objectMapper = objectMapper;
    }

    /** redis 里购物车单项的 JSON 结构 */
    @Data
    private static class CarRedisItem {
        private Long psid;
        private Integer cnt;
        private Integer selected;
    }

    private String key(Long uid) {
        return "car:" + uid;
    }

    // ==================== 列表 ====================

    @Override
    public List<CartItemVo> list(Long uid) {
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key(uid));
        if (entries.isEmpty()) {
            // redis 兜底：从数据库加载并回填
            List<Car> rows = carMapper.selectList(new LambdaQueryWrapper<Car>().eq(Car::getUserId, uid));
            for (Car row : rows) {
                CarRedisItem item = new CarRedisItem();
                item.setPsid(row.getPsid());
                item.setCnt(row.getCnt());
                item.setSelected(row.getSelected() == null ? 1 : row.getSelected());
                redisTemplate.opsForHash().put(key(uid), String.valueOf(row.getPsid()), toJson(item));
            }
            entries = redisTemplate.opsForHash().entries(key(uid));
        }

        List<CarRedisItem> items = entries.values().stream()
                .map(v -> fromJson(v.toString()))
                .filter(Objects::nonNull)
                .toList();
        if (items.isEmpty()) {
            return List.of();
        }
        return buildVos(items);
    }

    // ==================== 加入购物车 ====================

    @Override
    public void add(Long uid, Long psid, Integer cnt) {
        if (psid == null) throw new BusinessException("参数错误");
        int num = cnt == null ? 1 : cnt;
        if (num <= 0) throw new BusinessException("数量必须大于0");

        ProductStock stock = stockMapper.selectById(psid);
        if (stock == null) throw new BusinessException("商品规格不存在");
        if (stock.getStock() == null || stock.getStock() <= 0) throw new BusinessException("库存不足");

        CarRedisItem item = getItem(uid, psid);
        int newCnt = (item == null ? 0 : item.getCnt()) + num;
        // 超库存截断，防止比库存还多
        if (newCnt > stock.getStock()) newCnt = stock.getStock();

        CarRedisItem save = new CarRedisItem();
        save.setPsid(psid);
        save.setCnt(newCnt);
        save.setSelected(item == null ? 1 : item.getSelected());
        redisTemplate.opsForHash().put(key(uid), String.valueOf(psid), toJson(save));
    }

    // ==================== 更新数量 / 勾选 ====================

    @Override
    public void update(Long uid, Long psid, Integer cnt, Integer selected) {
        CarRedisItem item = getItem(uid, psid);
        if (item == null) throw new BusinessException("购物车里没有该商品");

        if (cnt != null) {
            if (cnt <= 0) {
                // 数量归零 = 移除
                delete(uid, psid);
                return;
            }
            // 超过库存截断
            ProductStock stock = stockMapper.selectById(psid);
            if (stock != null && stock.getStock() != null && cnt > stock.getStock()) {
                cnt = stock.getStock();
            }
            item.setCnt(cnt);
        }
        if (selected != null) {
            item.setSelected(selected == 1 ? 1 : 0);
        }
        redisTemplate.opsForHash().put(key(uid), String.valueOf(psid), toJson(item));
    }

    // ==================== 换规格 ====================

    @Override
    public void changeSpec(Long uid, Long oldPsid, Long newPsid) {
        if (oldPsid == null || newPsid == null || oldPsid.equals(newPsid)) {
            throw new BusinessException("参数错误");
        }
        CarRedisItem old = getItem(uid, oldPsid);
        if (old == null) {
            throw new BusinessException("购物车里没有该商品");
        }
        ProductStock oldStock = stockMapper.selectById(oldPsid);
        if (oldStock == null) {
            throw new BusinessException("原规格不存在");
        }
        ProductStock newStock = stockMapper.selectById(newPsid);
        if (newStock == null) {
            throw new BusinessException("目标规格不存在");
        }
        // 只允许换成同款商品的其他规格，防止误换成别家商品
        if (!oldStock.getProductId().equals(newStock.getProductId())) {
            throw new BusinessException("只能换成同款商品的其他规格");
        }
        if (newStock.getStock() == null || newStock.getStock() <= 0) {
            throw new BusinessException("该规格已无货");
        }

        int cnt = old.getCnt() == null ? 1 : old.getCnt();

        // 目标规格已在购物车里 → 合并数量（超库存截断）
        CarRedisItem exist = getItem(uid, newPsid);
        if (exist != null) {
            int merged = exist.getCnt() + cnt;
            if (merged > newStock.getStock()) merged = newStock.getStock();
            exist.setCnt(merged);
            redisTemplate.opsForHash().put(key(uid), String.valueOf(newPsid), toJson(exist));
        } else {
            if (cnt > newStock.getStock()) cnt = newStock.getStock();
            CarRedisItem save = new CarRedisItem();
            save.setPsid(newPsid);
            save.setCnt(cnt);
            save.setSelected(old.getSelected() == null ? 1 : old.getSelected());
            redisTemplate.opsForHash().put(key(uid), String.valueOf(newPsid), toJson(save));
        }

        // 删掉旧规格（redis + 数据库兜底，避免空 redis 回填把旧规格复活）
        redisTemplate.opsForHash().delete(key(uid), String.valueOf(oldPsid));
        try {
            carMapper.delete(new LambdaQueryWrapper<Car>()
                    .eq(Car::getUserId, uid)
                    .eq(Car::getPsid, oldPsid));
        } catch (Exception e) {
            log.warn("换规格删旧购物车数据库兜底失败 uid={} psid={}", uid, oldPsid, e);
        }
    }

    // ==================== 删除 ====================

    @Override
    public void delete(Long uid, Long psid) {
        redisTemplate.opsForHash().delete(key(uid), String.valueOf(psid));
        // 同步删数据库兜底行：否则「redis 空了 → 从 t_car 回填」会把刚删掉的商品复活
        try {
            carMapper.delete(new LambdaQueryWrapper<Car>()
                    .eq(Car::getUserId, uid)
                    .eq(Car::getPsid, psid));
        } catch (Exception e) {
            log.warn("删除购物车数据库兜底失败 uid={} psid={}", uid, psid, e);
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 读 redis 里某个 SKU 的购物车项
     */
    private CarRedisItem getItem(Long uid, Long psid) {
        Object v = redisTemplate.opsForHash().get(key(uid), String.valueOf(psid));
        return v == null ? null : fromJson(v.toString());
    }

    /**
     * 把 redis 里的购物车项联查 SKU + SPU，组装展示 VO
     */
    private List<CartItemVo> buildVos(List<CarRedisItem> items) {
        List<Long> psids = items.stream().map(CarRedisItem::getPsid).toList();
        Map<Long, ProductStock> stockMap = stockMapper.selectBatchIds(psids).stream()
                .collect(Collectors.toMap(ProductStock::getPsid, Function.identity()));

        List<Long> productIds = stockMap.values().stream()
                .map(ProductStock::getProductId).distinct().toList();
        Map<Long, Product> productMap = productIds.isEmpty() ? Map.of()
                : productMapper.selectBatchIds(productIds).stream()
                        .collect(Collectors.toMap(Product::getPid, Function.identity()));

        List<CartItemVo> vos = new ArrayList<>();
        for (CarRedisItem item : items) {
            ProductStock stock = stockMap.get(item.getPsid());
            if (stock == null) {
                continue; // SKU 已被删，忽略这条脏数据
            }
            Product product = productMap.get(stock.getProductId());
            if (product == null) {
                continue;
            }
            BigDecimal price = stock.getPrice() == null ? BigDecimal.ZERO : stock.getPrice();
            CartItemVo vo = new CartItemVo();
            vo.setId(item.getPsid());
            vo.setPsid(item.getPsid());
            vo.setProductId(product.getPid());
            vo.setProductName(product.getPname());
            vo.setProductImg(product.getImg());
            vo.setAttrsText(attrsText(stock.getAttrs()));
            vo.setPrice(price);
            vo.setCnt(item.getCnt() == null ? 1 : item.getCnt());
            vo.setSelected(item.getSelected() == null ? 1 : item.getSelected());
            vo.setSubtotal(price.multiply(BigDecimal.valueOf(vo.getCnt())));
            vos.add(vo);
        }
        return vos;
    }

    /**
     * attrs JSON → 可读文案，如 {"颜色":"红","配置":"低配"} → "颜色:红 配置:低配"
     */
    private String attrsText(String attrsJson) {
        if (attrsJson == null || attrsJson.isBlank() || "{}".equals(attrsJson)) {
            return "默认";
        }
        try {
            Map<String, Object> map = objectMapper.readValue(attrsJson, Map.class);
            return map.entrySet().stream()
                    .map(e -> e.getKey() + ":" + e.getValue())
                    .collect(Collectors.joining(" "));
        } catch (Exception e) {
            return attrsJson;
        }
    }

    private String toJson(CarRedisItem item) {
        try {
            return objectMapper.writeValueAsString(item);
        } catch (Exception e) {
            throw new BusinessException("序列化失败");
        }
    }

    private CarRedisItem fromJson(String json) {
        try {
            return objectMapper.readValue(json, CarRedisItem.class);
        } catch (Exception e) {
            log.warn("购物车缓存解析失败：{}", json);
            return null;
        }
    }
}

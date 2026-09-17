package com.ecommerce.ai.tool;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductStock;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.mapper.ProductStockMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 智能客服的「商品类」工具
 *
 * <p>模型通过这些方法查真实商品数据，避免凭空编造价格和库存。
 * 返回值统一是<b>紧凑的 JSON 字符串</b>：字段名取短的、长文本做截断，
 * 因为工具返回值会整段进入模型的上下文，越冗长越费 token 也越容易让模型跑偏。</p>
 *
 * <p>只查「上架」商品（status=1），下架商品对顾客不可见，客服也不应该提。</p>
 */
@Slf4j
public class ProductAiTools {

    /** 搜索最多返回几条，避免把整个商品库塞进上下文 */
    private static final int SEARCH_LIMIT = 5;

    /** SKU 最多返回几条 */
    private static final int SKU_LIMIT = 20;

    /** 详情文本截断长度 */
    private static final int DETAIL_MAX_LEN = 300;

    private final ProductMapper productMapper;
    private final ProductStockMapper stockMapper;
    private final ObjectMapper objectMapper;

    public ProductAiTools(ProductMapper productMapper,
                          ProductStockMapper stockMapper,
                          ObjectMapper objectMapper) {
        this.productMapper = productMapper;
        this.stockMapper = stockMapper;
        this.objectMapper = objectMapper;
    }

    @Tool(name = "searchProducts",
            description = "按关键词搜索在售商品，返回商品id(pid)、名称、价格、品牌。"
                    + "当顾客提到某类商品但没有给出具体商品id时，先用这个工具找到候选商品。")
    public String searchProducts(
            @ToolParam(description = "搜索关键词，例如：运动鞋、华为手机、连衣裙") String keyword) {

        if (keyword == null || keyword.isBlank()) {
            return json(Map.of("found", 0, "hint", "关键词为空，请向顾客确认想找什么商品"));
        }
        try {
            String like = "%" + keyword.trim() + "%";
            List<Product> list = productMapper.selectList(new LambdaQueryWrapper<Product>()
                    .eq(Product::getStatus, 1)
                    .and(w -> w.like(Product::getPname, like)
                            .or().like(Product::getSubName, like)
                            .or().like(Product::getBrandName, like))
                    .orderByDesc(Product::getSales)
                    .last("limit " + SEARCH_LIMIT));

            List<Map<String, Object>> items = new ArrayList<>();
            for (Product p : list) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("pid", p.getPid());
                m.put("name", p.getPname());
                m.put("price", p.getPrice());
                m.put("brand", p.getBrandName());
                items.add(m);
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("found", items.size());
            result.put("items", items);
            if (items.isEmpty()) {
                result.put("hint", "没有搜到相关商品，请如实告知顾客，不要编造");
            }
            return json(result);
        } catch (Exception e) {
            log.error("客服工具 searchProducts 执行失败 keyword=" + keyword, e);
            return json(Map.of("error", "商品查询暂时不可用，请稍后再试"));
        }
    }

    @Tool(name = "getProductDetail",
            description = "查询指定商品的详细信息和全部规格(SKU)的价格与库存。"
                    + "顾客问某个商品「多少钱」「有没有货」「有哪些规格」时，"
                    + "必须先用这个工具拿到真实数据再回答，不要凭记忆作答。")
    public String getProductDetail(
            @ToolParam(description = "商品id(pid)，来自 searchProducts 的返回结果") Long pid) {

        if (pid == null) {
            return json(Map.of("error", "缺少商品id"));
        }
        try {
            Product p = productMapper.selectById(pid);
            if (p == null || p.getStatus() == null || p.getStatus() != 1) {
                return json(Map.of("error", "该商品不存在或已下架"));
            }
            List<ProductStock> skus = stockMapper.selectList(new LambdaQueryWrapper<ProductStock>()
                    .eq(ProductStock::getProductId, pid)
                    .last("limit " + SKU_LIMIT));

            List<Map<String, Object>> skuList = new ArrayList<>();
            int totalStock = 0;
            for (ProductStock s : skus) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("spec", s.getAttrs());
                m.put("price", s.getPrice());
                m.put("stock", s.getStock());
                skuList.add(m);
                totalStock += s.getStock() == null ? 0 : s.getStock();
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("pid", p.getPid());
            result.put("name", p.getPname());
            result.put("subName", p.getSubName());
            result.put("brand", p.getBrandName());
            result.put("category", p.getCategoryName());
            result.put("lowestPrice", p.getPrice());
            result.put("totalStock", totalStock);
            result.put("inStock", totalStock > 0);
            result.put("detail", truncate(p.getDetail()));
            result.put("skus", skuList);
            return json(result);
        } catch (Exception e) {
            log.error("客服工具 getProductDetail 执行失败 pid=" + pid, e);
            return json(Map.of("error", "商品查询暂时不可用，请稍后再试"));
        }
    }

    // ==================== 私有方法 ====================

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= DETAIL_MAX_LEN ? text : text.substring(0, DETAIL_MAX_LEN) + "...";
    }

    private String json(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            // 序列化失败不该让整轮对话崩掉，退化成一句纯文本
            return "{\"error\":\"工具结果序列化失败\"}";
        }
    }
}

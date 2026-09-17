package com.ecommerce.service.impl;

import cn.hutool.core.bean.BeanUtil;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ecommerce.ai.event.ProductVectorEvent;
import com.ecommerce.document.ProductDocument;
import com.ecommerce.dto.CreateProductDto;
import com.ecommerce.dto.StockItemDto;
import com.ecommerce.dto.UpdateProductDto;
import com.ecommerce.entity.Category;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.ProductStock;
import com.ecommerce.exception.BusinessException;
import com.ecommerce.mapper.CategoryMapper;
import com.ecommerce.mapper.ProductMapper;
import com.ecommerce.mapper.ProductStockMapper;
import com.ecommerce.service.IProductIndexService;
import com.ecommerce.service.IProductService;
import com.ecommerce.vo.ProductDetailVo;
import com.ecommerce.vo.ProductSearchVo;
import com.ecommerce.vo.ProductVo;
import com.ecommerce.vo.SkuVo;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.query.HighlightQuery;
import org.springframework.data.elasticsearch.core.query.highlight.Highlight;
import org.springframework.data.elasticsearch.core.query.highlight.HighlightField;
import org.springframework.data.elasticsearch.core.query.highlight.HighlightParameters;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 商品服务实现
 *
 * <p>热点逻辑：商品详情被访问时，把 UV(HLL) 和 PV 记到 redis；
 * {@code HotProductTask} 每分钟按 {@code 0.3*销量 + 0.6*UV + 0.2*PV + 0.3*评分} 计算热度写入
 * zset(product:hot)。首页分页优先读这个 zset，没数据时回退数据库兜底。</p>
 */
@Slf4j
@Service
public class ProductServiceImpl extends ServiceImpl<ProductMapper, Product> implements IProductService {

    /** 热点排序 zset */
    public static final String HOT_ZSET_KEY = "product:hot";

    private final ProductStockMapper stockMapper;
    private final CategoryMapper categoryMapper;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final IProductIndexService productIndexService;
    private final ElasticsearchOperations esOperations;
    private final ApplicationEventPublisher eventPublisher;

    public ProductServiceImpl(ProductStockMapper stockMapper,
                              CategoryMapper categoryMapper,
                              StringRedisTemplate redisTemplate,
                              ObjectMapper objectMapper,
                              IProductIndexService productIndexService,
                              ElasticsearchOperations esOperations,
                              ApplicationEventPublisher eventPublisher) {
        this.stockMapper = stockMapper;
        this.categoryMapper = categoryMapper;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.productIndexService = productIndexService;
        this.esOperations = esOperations;
        this.eventPublisher = eventPublisher;
    }

    // ==================== 新增商品 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(CreateProductDto dto) {
        Category category = requireCategory(dto.getCategoryId());
        // 底价一律由服务端按 SKU 重算：它参与搜索排序和列表展示，不能跟 SKU 脱节
        BigDecimal lowestPrice = lowestSkuPrice(dto.getSkus());

        // SPU
        Product p = new Product();
        BeanUtil.copyProperties(dto, p);
        p.setCategoryName(category.getCname());
        p.setStoreId(0L);
        p.setPrice(lowestPrice);
        if (p.getStatus() == null) p.setStatus(1);
        Date now = new Date();
        p.setCreateTime(now);
        p.setUpdateTime(now);
        save(p);

        syncEsQuietly(p.getPid());

        // SKU 列表
        for (StockItemDto sku : dto.getSkus()) {
            stockMapper.insert(buildSku(p.getPid(), sku, now));
        }

        // 向量化入库：发事件，等事务提交后由 ProductVectorSyncListener 异步处理。
        // 不能在这里直接调 —— 事务还没提交，异步线程会读不到这条新商品。
        eventPublisher.publishEvent(ProductVectorEvent.sync(p.getPid()));
    }

    // ==================== 编辑商品 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(UpdateProductDto dto) {
        Product existing = getById(dto.getPid());
        if (existing == null) {
            throw new BusinessException("商品不存在");
        }
        Category category = requireCategory(dto.getCategoryId());
        BigDecimal lowestPrice = lowestSkuPrice(dto.getSkus());

        Product p = new Product();
        BeanUtil.copyProperties(dto, p);
        p.setPid(dto.getPid());
        p.setCategoryName(category.getCname());
        p.setPrice(lowestPrice);
        p.setUpdateTime(new Date());
        // 刻意不 set 的字段：sales / rating / createTime / storeId。
        // MyBatis-Plus 默认 NOT_NULL 策略下 null 字段不进 UPDATE，所以这些统计与历史字段不会被覆盖。
        // status 则跟着表单走：DTO 里带了就更新（编辑表单有上下架单选），没带就保持原值。
        // 同步逻辑对两种状态都成立——下架时 syncOne/ syncVector 会把索引和向量一并删掉。
        updateById(p);

        Date now = new Date();
        for (StockItemDto sku : dto.getSkus()) {
            if (sku.getPsid() == null) {
                // 新增规格
                stockMapper.insert(buildSku(dto.getPid(), sku, now));
                continue;
            }
            // 更新已有规格：先确认这个 psid 真属于本商品，防止越权改到别人的 SKU
            ProductStock exist = stockMapper.selectById(sku.getPsid());
            if (exist == null || !dto.getPid().equals(exist.getProductId())) {
                throw new BusinessException("规格不存在或不属于该商品：" + sku.getPsid());
            }
            ProductStock up = new ProductStock();
            up.setPsid(sku.getPsid());
            up.setStock(sku.getStock());
            up.setPrice(sku.getPrice());
            up.setAttrs(writeJson(sku.getAttrs() == null ? Map.of() : sku.getAttrs()));
            up.setUpdateTime(now);
            stockMapper.updateById(up);
        }

        syncEsQuietly(dto.getPid());
        // 同上：提交后再重建向量，否则异步线程会读到修改前的旧值
        eventPublisher.publishEvent(ProductVectorEvent.sync(dto.getPid()));
    }

    // ==================== 上下架 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long pid, Integer status) {
        if (status == null || (status != 1 && status != 2)) {
            throw new BusinessException("状态只能是 1(上架) 或 2(下架)");
        }
        if (getById(pid) == null) {
            throw new BusinessException("商品不存在");
        }
        Product p = new Product();
        p.setPid(pid);
        p.setStatus(status);
        p.setUpdateTime(new Date());
        updateById(p);

        // 下架时 syncOne 会把文档从搜索索引里删掉；上架则写入
        syncEsQuietly(pid);
        // 向量同步同样等提交后；上架重建、下架移除
        eventPublisher.publishEvent(status == 1
                ? ProductVectorEvent.sync(pid)
                : ProductVectorEvent.remove(pid));
    }

    // ==================== 首页分页（热点） ====================

    @Override
    public IPage<ProductVo> page(int page, int size, Long categoryId, String keyword) {
        if (page < 1) page = 1;
        if (size < 1 || size > 100) size = 10;

        boolean hasFilter = (categoryId != null && categoryId > 0)
                || (keyword != null && !keyword.isBlank());

        // 带过滤条件：关键词走 ES 全文搜索（内部自动降级 DB），纯分类浏览走数据库
        if (hasFilter) {
            if (keyword != null && !keyword.isBlank()) {
                return search(page, size, categoryId, keyword, "default")
                        .convert(this::toProductVo);
            }
            LambdaQueryWrapper<Product> base = new LambdaQueryWrapper<Product>()
                    .eq(Product::getStatus, 1);
            if (categoryId != null && categoryId > 0) {
                base.eq(Product::getCategoryId, categoryId);
            }
            base.orderByDesc(Product::getSales).orderByDesc(Product::getRating);
            return toVoPage(page(new Page<>(page, size), base));
        }

        // ① 无过滤：优先热点 zset
        Long hotCount = redisTemplate.opsForZSet().size(HOT_ZSET_KEY);
        if (hotCount != null && hotCount > 0) {
            long start = (long) (page - 1) * size;
            long end = start + size - 1;
            Set<String> objs = redisTemplate.opsForZSet().reverseRange(HOT_ZSET_KEY, start, end);
            if (objs != null && !objs.isEmpty()) {
                List<Long> pids = objs.stream()
                        .map(o -> Long.valueOf(o.toString()))
                        .toList();
                Map<Long, Product> map = listByIds(pids).stream()
                        .collect(Collectors.toMap(Product::getPid, Function.identity()));
                // 按 zset 顺序输出，保证"热度最高的在前"
                List<ProductVo> vos = new ArrayList<>();
                for (Long pid : pids) {
                    Product prod = map.get(pid);
                    if (prod != null) vos.add(toVo(prod));
                }
                Page<ProductVo> result = new Page<>(page, size, hotCount);
                result.setRecords(vos);
                return result;
            }
        }

        // ② 回退：数据库按销量/评分排（首屏或热点还没跑出来）
        return toVoPage(page(new Page<>(page, size), new LambdaQueryWrapper<Product>()
                .eq(Product::getStatus, 1)
                .orderByDesc(Product::getSales)
                .orderByDesc(Product::getRating)));
    }

    /**
     * Product 分页 → ProductVo 分页
     */
    private Page<ProductVo> toVoPage(Page<Product> db) {
        Page<ProductVo> result = new Page<>(db.getCurrent(), db.getSize(), db.getTotal());
        result.setRecords(db.getRecords().stream().map(this::toVo).toList());
        return result;
    }

    // ==================== ES 全文搜索 ====================

    @Override
    public IPage<ProductSearchVo> search(int page, int size, Long categoryId, String keyword, String sort) {
        if (page < 1) page = 1;
        if (size < 1 || size > 100) size = 10;
        if (keyword == null || keyword.isBlank()) {
            // 无关键词退化为数据库分页（销量/评分倒序）
            return dbSearch(page, size, categoryId, null);
        }
        try {
            return esSearch(page, size, categoryId, keyword.trim(), sort);
        } catch (Exception e) {
            // 同上：这里是 MyBatis 的 Log，不支持 {} 占位符，必须拼接
            log.warn("ES 搜索异常，降级数据库搜索。keyword=" + keyword + "，原因：" + e.getMessage());
            return dbSearch(page, size, categoryId, keyword);
        }
    }

    /**
     * ES 多字段搜索：bool(must=multiMatch, filter=[status=1, categoryId?]) + 高亮 + 排序 + 分页。
     * 名称权重最高（^3），副标题/品牌次之（^2），类目/详情参与匹配。
     */
    private IPage<ProductSearchVo> esSearch(int page, int size, Long categoryId, String keyword, String sort) {
        // ① 查询条件：只搜上架商品，可按类目过滤
        Query boolQuery = Query.of(q -> q.bool(b -> {
            b.must(Query.of(m -> m.multiMatch(mm -> mm
                    .fields(List.of("pname^3", "subName^2", "brandName^2", "categoryName", "detail"))
                    .query(keyword))));
            b.filter(Query.of(f -> f.term(t -> t.field("status").value(1))));
            if (categoryId != null && categoryId > 0) {
                b.filter(Query.of(f -> f.term(t -> t.field("categoryId").value(categoryId))));
            }
            return b;
        }));

        // ② 高亮：命中词用 <em> 包裹，前端 v-html 渲染标红
        HighlightParameters highlightParams = HighlightParameters.builder()
                .withPreTags("<em>")
                .withPostTags("</em>")
                .build();
        Highlight highlight = new Highlight(highlightParams,
                List.of(new HighlightField("pname"), new HighlightField("subName")));
        HighlightQuery highlightQuery = new HighlightQuery(highlight, ProductDocument.class);

        // ③ 排序：默认按相关度(_score)，其余按销量/价格/评分
        Sort esSort = switch (sort == null ? "default" : sort) {
            case "salesDesc" -> Sort.by(Sort.Direction.DESC, "sales");
            case "priceAsc" -> Sort.by(Sort.Direction.ASC, "price");
            case "priceDesc" -> Sort.by(Sort.Direction.DESC, "price");
            case "ratingDesc" -> Sort.by(Sort.Direction.DESC, "rating");
            default -> Sort.unsorted();
        };

        NativeQuery nativeQuery = NativeQuery.builder()
                .withQuery(boolQuery)
                .withHighlightQuery(highlightQuery)
                .withPageable(PageRequest.of(page - 1, size))
                .withSort(esSort)
                .build();

        SearchHits<ProductDocument> hits = esOperations.search(nativeQuery, ProductDocument.class,
                IndexCoordinates.of("product"));

        // ④ 组装 VO（叠加高亮片段）
        List<ProductSearchVo> vos = hits.stream().map(hit -> {
            ProductSearchVo vo = toSearchVo(hit.getContent());
            List<String> pnameHl = hit.getHighlightFields().get("pname");
            if (pnameHl != null && !pnameHl.isEmpty()) {
                vo.setHighlightPname(String.join("", pnameHl));
            }
            List<String> subHl = hit.getHighlightFields().get("subName");
            if (subHl != null && !subHl.isEmpty()) {
                vo.setHighlightSubName(String.join("", subHl));
            }
            return vo;
        }).toList();

        Page<ProductSearchVo> result = new Page<>(page, size, hits.getTotalHits());
        result.setRecords(vos);
        return result;
    }

    /**
     * 降级：数据库 LIKE 搜索（与 ES 覆盖同样字段，无高亮）。
     * 语义：任意字段含关键词即命中，按销量/评分倒序。
     */
    private IPage<ProductSearchVo> dbSearch(int page, int size, Long categoryId, String keyword) {
        LambdaQueryWrapper<Product> base = new LambdaQueryWrapper<Product>()
                .eq(Product::getStatus, 1);
        if (categoryId != null && categoryId > 0) {
            base.eq(Product::getCategoryId, categoryId);
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim() + "%";
            base.and(w -> w.like(Product::getPname, like)
                    .or().like(Product::getSubName, like)
                    .or().like(Product::getBrandName, like)
                    .or().like(Product::getCategoryName, like));
        }
        base.orderByDesc(Product::getSales).orderByDesc(Product::getRating);
        Page<Product> db = page(new Page<>(page, size), base);
        Page<ProductSearchVo> result = new Page<>(db.getCurrent(), db.getSize(), db.getTotal());
        result.setRecords(db.getRecords().stream().map(p -> {
            ProductSearchVo vo = new ProductSearchVo();
            BeanUtil.copyProperties(p, vo);
            return vo;
        }).toList());
        return result;
    }

    /**
     * ES 文档 → 搜索 VO（Double → BigDecimal 精度还原）
     */
    private ProductSearchVo toSearchVo(ProductDocument doc) {
        ProductSearchVo vo = new ProductSearchVo();
        vo.setPid(doc.getPid());
        vo.setPname(doc.getPname());
        vo.setSubName(doc.getSubName());
        vo.setBrandName(doc.getBrandName());
        vo.setCategoryName(doc.getCategoryName());
        vo.setPrice(doc.getPrice() == null ? null : BigDecimal.valueOf(doc.getPrice()));
        vo.setImg(doc.getImg());
        vo.setSales(doc.getSales());
        vo.setRating(doc.getRating() == null ? null : BigDecimal.valueOf(doc.getRating()));
        return vo;
    }

    /**
     * 搜索 VO → 普通商品 VO（首页 /page 复用搜索时剥离高亮字段）
     */
    private ProductVo toProductVo(ProductSearchVo vo) {
        ProductVo pv = new ProductVo();
        BeanUtil.copyProperties(vo, pv);
        return pv;
    }

    // ==================== 商品详情 + UV/PV ====================

    @Override
    public ProductDetailVo detail(Long pid, String clientId) {
        // 记录 UV(唯一访客，HLL 去重) 和 PV(访问量)
        if (clientId != null && !clientId.isBlank()) {
            redisTemplate.opsForHyperLogLog().add("product:uv:" + pid, clientId);
        }
        redisTemplate.opsForValue().increment("product:pv:" + pid);

        Product p = getById(pid);
        if (p == null) {
            throw new BusinessException("商品不存在");
        }
        List<ProductStock> skus = stockMapper.selectList(new LambdaQueryWrapper<ProductStock>()
                .eq(ProductStock::getProductId, pid));

        ProductDetailVo vo = new ProductDetailVo();
        vo.setProduct(toVo(p));
        vo.setSkus(skus.stream().map(this::toSkuVo).toList());
        return vo;
    }

    // ==================== 私有方法 ====================

    /**
     * 校验类目存在并返回它
     */
    private Category requireCategory(Long categoryId) {
        Category category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException("类目不存在");
        }
        return category;
    }

    /**
     * 底价 = 所有 SKU 里的最低价。
     * 全流程不信任前端传来的 price，避免「底价与 SKU 不一致」导致列表/搜索排序失真。
     */
    private BigDecimal lowestSkuPrice(List<StockItemDto> skus) {
        return skus.stream()
                .map(StockItemDto::getPrice)
                .filter(Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElseThrow(() -> new BusinessException("请至少填写一个规格的价格"));
    }

    /**
     * StockItemDto → ProductStock 实体（新增用；更新走单独的字段拼装，避免误改 createTime）
     */
    private ProductStock buildSku(Long pid, StockItemDto sku, Date now) {
        ProductStock ps = new ProductStock();
        ps.setProductId(pid);
        ps.setStock(sku.getStock());
        ps.setPrice(sku.getPrice());
        ps.setAttrs(writeJson(sku.getAttrs() == null ? Map.of() : sku.getAttrs()));
        ps.setCreateTime(now);
        ps.setUpdateTime(now);
        return ps;
    }

    /**
     * 增量同步 ES 索引：失败只记日志，不影响主流程，可稍后用 /search/sync 全量兜底。
     *
     * <p>注意日志用字符串拼接而不是 {@code {}} 占位符：本类继承了 ServiceImpl，
     * 自带的 {@code protected Log log}（MyBatis）会遮蔽 Lombok 的 @Slf4j，
     * 而 MyBatis 的 Log 不支持占位符替换，写了 {@code {}} 只会原样打印出来。</p>
     */
    private void syncEsQuietly(Long pid) {
        try {
            productIndexService.syncOne(pid);
        } catch (Exception e) {
            log.error("商品索引增量同步失败 pid=" + pid + "（不影响主流程，可稍后全量同步）", e);
        }
    }

    private ProductVo toVo(Product p) {
        ProductVo vo = new ProductVo();
        BeanUtil.copyProperties(p, vo);
        return vo;
    }

    private SkuVo toSkuVo(ProductStock ps) {
        SkuVo vo = new SkuVo();
        BeanUtil.copyProperties(ps, vo);
        return vo;
    }

    private String writeJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            throw new BusinessException("参数格式错误");
        }
    }
}

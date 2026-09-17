package com.ecommerce.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.ecommerce.dto.CreateProductDto;
import com.ecommerce.dto.UpdateProductDto;
import com.ecommerce.service.IProductIndexService;
import com.ecommerce.service.IProductService;
import com.ecommerce.util.R;
import com.ecommerce.vo.ProductDetailVo;
import com.ecommerce.vo.ProductSearchVo;
import com.ecommerce.vo.ProductVo;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商品接口
 *
 * <pre>
 * 公开：GET  /shop/product/page         首页商品分页（热点优先，DB 兜底；带关键词走 ES）
 * 公开：GET  /shop/product/search       商品全文搜索（ES 多字段 + 高亮 + 排序，异常降级 DB）
 * 公开：GET  /shop/product/detail/{pid} 商品详情（SPU+SKU，顺手记 UV/PV）
 * 需登录：POST /shop/product/add         新增商品（SPU + SKU 列表）
 * 需登录：PUT  /shop/product/update      编辑商品（带 psid 的 SKU 更新，不带的新增）
 * 需登录：POST /shop/product/status      商品上下架（同步增删 ES 索引与 AI 向量）
 * 需登录：POST /shop/product/search/sync 全量重建 ES 商品索引（排查/首次接入用）
 * </pre>
 */
@RestController
@RequestMapping("/shop/product")
public class ProductController {

    private final IProductService productService;
    private final IProductIndexService productIndexService;

    public ProductController(IProductService productService, IProductIndexService productIndexService) {
        this.productService = productService;
        this.productIndexService = productIndexService;
    }

    /**
     * 新增商品（后台/商家用，暂无独立后台，先放这里）
     */
    @PostMapping("/add")
    public R<String> add(@Valid @RequestBody CreateProductDto dto) {
        productService.add(dto);
        return R.success("添加成功");
    }

    /**
     * 编辑商品（前端「发布商品」页的编辑模式）
     */
    @PutMapping("/update")
    public R<String> update(@Valid @RequestBody UpdateProductDto dto) {
        productService.update(dto);
        return R.success("修改成功");
    }

    /**
     * 商品上下架。下架会同时从 ES 搜索索引和 AI 向量库移除，顾客搜不到也推荐不到。
     *
     * @param status 1 上架 2 下架
     */
    @PostMapping("/status")
    public R<String> updateStatus(@RequestParam Long pid,
                                  @RequestParam Integer status) {
        productService.updateStatus(pid, status);
        return R.success(status == 1 ? "已上架" : "已下架");
    }

    /**
     * 商品分页：热点 zset 有数据按热度倒序，否则按销量/评分排。
     * 可带 categoryId 按类目过滤、keyword 按名称/副标题/品牌模糊搜索。
     */
    @GetMapping("/page")
    public R<IPage<ProductVo>> page(@RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "10") int size,
                                    @RequestParam(required = false) Long categoryId,
                                    @RequestParam(required = false) String keyword) {
        return R.success(productService.page(page, size, categoryId, keyword));
    }

    /**
     * 商品全文搜索（ES）：多字段匹配 + 命中高亮 + 类目过滤 + 排序 + 分页。
     * ES 不可用时服务内部自动降级数据库 LIKE 搜索（无高亮），前端无需感知。
     *
     * @param sort 排序：default（相关度）/ salesDesc / priceAsc / priceDesc / ratingDesc
     */
    @GetMapping("/search")
    public R<IPage<ProductSearchVo>> search(@RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) Long categoryId,
                                            @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "10") int size,
                                            @RequestParam(defaultValue = "default") String sort) {
        return R.success(productService.search(page, size, categoryId, keyword, sort));
    }

    /**
     * 全量重建 ES 商品索引（从数据库重新灌入所有上架商品）。
     * 首次接入 ES / 手工修正索引时调用，返回同步条数。
     */
    @PostMapping("/search/sync")
    public R<Integer> syncIndex() {
        return R.success(productIndexService.syncAll());
    }

    /**
     * 商品详情：返回 SPU + SKU 列表。
     * clientId 是前端生成的访客标识（存在 localStorage），用于 UV 去重统计。
     */
    @GetMapping("/detail/{pid}")
    public R<ProductDetailVo> detail(@PathVariable Long pid,
                                     @RequestParam(value = "clientId", required = false) String clientId) {
        return R.success(productService.detail(pid, clientId));
    }
}

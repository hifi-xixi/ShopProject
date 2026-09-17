package com.ecommerce.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 单个 SKU 入参
 *
 * <p>attrs 是规格组合，如 {"颜色":"红","配置":"低配"}，存储时序列化为 JSON。</p>
 */
@Data
public class StockItemDto {

    /**
     * SKU id。
     * 新增商品时不需要传（留空即新增）；
     * 编辑商品时带上表示「更新这个已有 SKU」，不带的表示「新增一个 SKU」。
     * 注意：编辑时不会删除任何 SKU —— 购物车和订单明细都引用 psid，删掉会产生悬空引用。
     */
    private Long psid;

    /** 规格组合 */
    private Map<String, String> attrs;

    /** 库存量 */
    @NotNull(message = "SKU库存不能为空")
    @Min(value = 0, message = "SKU库存不能为负数")
    private Integer stock;

    /** 真实价格 */
    @NotNull(message = "SKU价格不能为空")
    @Min(value = 0, message = "SKU价格不能为负数")
    private BigDecimal price;
}

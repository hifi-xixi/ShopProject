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

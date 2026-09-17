package com.ecommerce.ai.vo;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 订单分页结构（智能客服查订单用）
 *
 * <p>对应 shop-order 返回的 MyBatis-Plus {@code IPage} 的 JSON 形状。
 * 这里用具体类而不是直接复用 {@code IPage}：{@code IPage} 是接口，Feign 的 Jackson 解码器无法实例化。</p>
 */
@Data
@NoArgsConstructor
public class AiOrderPageVo {

    /** 当前页数据 */
    private List<AiOrderVo> records;

    /** 总条数 */
    private long total;
}

package com.ecommerce.ai.vo;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 「图片生成商品详情」返回的草稿
 *
 * <p>这是一份<b>建议稿</b>而不是最终数据：模型只能看图，看不出真实价格和库存，
 * 所以这里只给可从图片推断的字段，价格/库存/SKU 仍由商家在表单里填写。
 * 前端拿到后回填表单，商家确认/修改后再提交新增商品接口。</p>
 */
@Data
@NoArgsConstructor
public class AiProductDraftVo {

    /** 商品名称 */
    private String pname;

    /** 副标题 / 卖点一句话 */
    private String subName;

    /** 品牌（图上没有品牌信息时为空） */
    private String brandName;

    /** 推荐类目 id：由模型从后端给出的真实类目列表里选，可直接用于提交 */
    private Long categoryId;

    /** 推荐类目名称（回显用） */
    private String categoryName;

    /** 商品详情：多段文字描述，供详情页展示 */
    private String detail;

    /** 卖点标签，前端可渲染成小标签 */
    private List<String> sellingPoints;

    /** 建议的规格维度名（如 ["颜色","尺码"]），供前端预生成 SKU 表格；不是真实 SKU */
    private List<String> specNames;
}

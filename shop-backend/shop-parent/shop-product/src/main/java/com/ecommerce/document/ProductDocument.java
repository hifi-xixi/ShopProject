package com.ecommerce.document;

import com.ecommerce.entity.Product;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;
import org.springframework.data.elasticsearch.annotations.Setting;

import java.util.Date;

/**
 * ES 商品索引文档（对应 t_product，索引名 product）
 *
 * <p>只索引「上架」商品用于搜索。检索字段用 text（中文分词建议生产装 IK 插件后，
 * 把 {@code pname/subName/detail} 的 analyzer 换成 {@code ik_max_word}，搜索更准）；
 * 过滤/排序字段用 keyword / 数值类型。</p>
 */
@Data
@Document(indexName = "product")
@Setting(shards = 1, replicas = 0)
public class ProductDocument {

    /** 商品id（SPU） */
    @Id
    private Long pid;

    /** 商品名称：主搜索字段，命中时高亮 */
    @Field(type = FieldType.Text)
    private String pname;

    /** 副标题/卖点：可搜，命中时高亮 */
    @Field(type = FieldType.Text)
    private String subName;

    /** 品牌：可搜 */
    @Field(type = FieldType.Text)
    private String brandName;

    /** 类目id：精确过滤 */
    @Field(type = FieldType.Long)
    private Long categoryId;

    /** 类目名称：可搜 */
    @Field(type = FieldType.Text)
    private String categoryName;

    /** 底价：排序/范围过滤 */
    @Field(type = FieldType.Double)
    private Double price;

    /** 商品图片（七牛 key 或完整 URL）：原样返回 */
    @Field(type = FieldType.Keyword)
    private String img;

    /** 销量：排序 */
    @Field(type = FieldType.Integer)
    private Integer sales;

    /** 评分：排序 */
    @Field(type = FieldType.Double)
    private Double rating;

    /** 状态：1 上架 2 下架（只索引上架，留字段便于排查/将来过滤） */
    @Field(type = FieldType.Integer)
    private Integer status;

    /** 商品详情：长文本可搜 */
    @Field(type = FieldType.Text)
    private String detail;

    /** 创建时间 */
    @Field(type = FieldType.Date)
    private Date createTime;

    /** 实体 → 文档 */
    public static ProductDocument from(Product p) {
        ProductDocument d = new ProductDocument();
        d.setPid(p.getPid());
        d.setPname(p.getPname());
        d.setSubName(p.getSubName());
        d.setBrandName(p.getBrandName());
        d.setCategoryId(p.getCategoryId());
        d.setCategoryName(p.getCategoryName());
        d.setPrice(p.getPrice() == null ? null : p.getPrice().doubleValue());
        d.setImg(p.getImg());
        d.setSales(p.getSales());
        d.setRating(p.getRating() == null ? null : p.getRating().doubleValue());
        d.setStatus(p.getStatus());
        d.setDetail(p.getDetail());
        d.setCreateTime(p.getCreateTime());
        return d;
    }
}

package com.ecommerce.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * 商品类目实体，对应表 t_category
 *
 * <p>类目是树形结构：根类目 pid=0，子类目 pid=父类目 cid。
 * 理论上商品归属的类目应该是叶子类目。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_category")
public class Category {

    /** 类目id，自增 */
    @TableId(type = IdType.AUTO)
    private Long cid;

    /** 类目名称 */
    private String cname;

    /** 层级：1 一级 2 二级 3 三级 */
    private Integer clevel;

    /** 父级类目id，根类目=0 */
    private Long pid;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;

    private String yl1;
    private String yl2;
}

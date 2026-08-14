package com.ecommerce.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * 收货地址实体，对应表 t_address
 *
 * <p>注意：uid 字段一律来自网关注入的请求头 userId，接口入参不接受前端传 uid，
 * 防止越权操作别人的地址。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_address")
public class Address {

    /** 主键，自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 归属用户 id（来自网关注入的 userId 头） */
    private Long uid;

    /** 收货人 */
    private String receiver;

    /** 联系电话 */
    private String phone;

    /** 省 */
    private String province;

    /** 市 */
    private String city;

    /** 区/县 */
    private String district;

    /** 详细地址 */
    private String detail;

    /** 是否默认地址：0 否，1 是（同一用户默认地址只能有一个） */
    private Integer isDefault;

    /** 创建时间 */
    private Date createTime;

    /** 更新时间 */
    private Date updateTime;
}

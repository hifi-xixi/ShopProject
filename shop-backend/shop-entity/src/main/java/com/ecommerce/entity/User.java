package com.ecommerce.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.util.Date;

@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_user")
public class User {
    @TableId(type = IdType.AUTO)
    private Long uid;
    private String uname;
    private String upass;
    private String phone;
    private String email;
    private String photo;
    private String sex;
    private Date createTime;
    private String yl1;
    private String yl2;
    private String yl3;
    private String yl4;
}

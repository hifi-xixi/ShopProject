package com.ecommerce.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecommerce.entity.User;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<User> {

    User selectByUname(String uname);

    User selectByUnameAndPass(String uname, String upass);

    int countByUname(String uname);

    int countByEmail(String email);

    int countByPhone(String phone);

    int insertUser(User user);
}

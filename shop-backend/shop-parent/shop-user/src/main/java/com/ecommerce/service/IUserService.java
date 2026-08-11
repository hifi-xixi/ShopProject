package com.ecommerce.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ecommerce.entity.User;

public interface IUserService extends IService<User> {

    void sendMailCode(String mail, String code);

    String register(User user, String mailCode);

    User login(String uname, String upass);
}

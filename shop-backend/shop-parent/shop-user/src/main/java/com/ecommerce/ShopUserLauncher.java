package com.ecommerce;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.ecommerce.mapper")
public class ShopUserLauncher {
    public static void main(String[] args) {
        SpringApplication.run(ShopUserLauncher.class, args);
    }
}
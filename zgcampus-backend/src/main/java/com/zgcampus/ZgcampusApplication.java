package com.zgcampus;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * ZGcampus 校园论坛系统启动类
 */
@SpringBootApplication
@MapperScan("com.zgcampus.mapper")
public class ZgcampusApplication {

    public static void main(String[] args) {
        SpringApplication.run(ZgcampusApplication.class, args);
    }
}

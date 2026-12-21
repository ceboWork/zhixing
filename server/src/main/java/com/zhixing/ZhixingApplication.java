package com.zhixing;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.zhixing.mapper")
public class ZhixingApplication {

    public static void main(String[] args) {
        SpringApplication.run(ZhixingApplication.class, args);
    }
}

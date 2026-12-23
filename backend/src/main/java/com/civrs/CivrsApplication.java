package com.civrs;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;


@SpringBootApplication
@EnableScheduling
@EnableMethodSecurity
@MapperScan(basePackages = {"com.civrs.modules.core", "com.civrs.modules.ext"}, annotationClass = org.apache.ibatis.annotations.Mapper.class)
public class CivrsApplication {
    public static void main(String[] args) {
        SpringApplication.run(CivrsApplication.class, args);
    }
}


package com.vibematch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import com.vibematch.config.HumeApiProperties;

@SpringBootApplication
@EnableConfigurationProperties(HumeApiProperties.class)
public class VibeMatchApplication {
    public static void main(String[] args) {
        SpringApplication.run(VibeMatchApplication.class, args);
    }
}

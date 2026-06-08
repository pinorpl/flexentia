package com.flexentia.dynamicmodel;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class DynamicModelServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(DynamicModelServiceApplication.class, args);
    }
}

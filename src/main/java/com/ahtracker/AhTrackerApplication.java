package com.ahtracker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AhTrackerApplication {

    public static void main(String[] args) {
        SpringApplication.run(AhTrackerApplication.class, args);
    }
}

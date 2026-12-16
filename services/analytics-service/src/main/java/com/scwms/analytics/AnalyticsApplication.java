package com.scwms.analytics;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = {"com.scwms.analytics", "com.scwms.common"})
@EntityScan(basePackages = {"com.scwms.analytics", "com.scwms.common"})
@EnableJpaRepositories(basePackages = {"com.scwms.analytics"})
public class AnalyticsApplication {

    public static void main(String[] args) {
        SpringApplication.run(AnalyticsApplication.class, args);
    }
}
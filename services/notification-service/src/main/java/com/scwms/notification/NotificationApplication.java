package com.scwms.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = {"com.scwms.notification", "com.scwms.common"})
@EntityScan(basePackages = {"com.scwms.notification", "com.scwms.common"})
@EnableJpaRepositories(basePackages = {"com.scwms.notification"})
public class NotificationApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationApplication.class, args);
    }
}
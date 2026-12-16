package com.scwms.fulfilment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = {"com.scwms.fulfilment", "com.scwms.common"})
@EntityScan(basePackages = {"com.scwms.fulfilment", "com.scwms.common"})
@EnableJpaRepositories(basePackages = {"com.scwms.fulfilment"})
public class FulfilmentApplication {

    public static void main(String[] args) {
        SpringApplication.run(FulfilmentApplication.class, args);
    }
}
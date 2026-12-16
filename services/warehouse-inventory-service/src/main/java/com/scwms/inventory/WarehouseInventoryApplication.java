package com.scwms.inventory;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = {"com.scwms.inventory", "com.scwms.common"})
@EntityScan(basePackages = {"com.scwms.inventory", "com.scwms.common"})
@EnableJpaRepositories(basePackages = {"com.scwms.inventory"})
public class WarehouseInventoryApplication {

    public static void main(String[] args) {
        SpringApplication.run(WarehouseInventoryApplication.class, args);
    }
}
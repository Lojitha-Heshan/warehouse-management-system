package com.scwms.procurement;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = {"com.scwms.procurement", "com.scwms.common"})
@EntityScan(basePackages = {"com.scwms.procurement", "com.scwms.common"})
@EnableJpaRepositories(basePackages = {"com.scwms.procurement"})
public class ProcurementApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProcurementApplication.class, args);
    }
}
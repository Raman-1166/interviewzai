package com.hrroundtrainer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class HrRoundTrainerApplication {

    public static void main(String[] args) {
        SpringApplication.run(HrRoundTrainerApplication.class, args);
    }
}

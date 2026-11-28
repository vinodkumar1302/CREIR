package com.vinod.creir.riskdetection;

import org.springframework.boot.SpringApplication;

public class TestRiskDetectionServiceApplication {

    public static void main(String[] args) {
        SpringApplication.from(RiskDetectionServiceApplication::main).with(TestcontainersConfiguration.class).run(args);
    }

}

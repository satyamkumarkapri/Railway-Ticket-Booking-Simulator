package com.railway.infrastructure;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Spring Boot application entry point for the complete modular monolith
 * (Parts 1, 2, and 3 integrated over PostgreSQL + Flyway + Micrometer + Actuator).
 */
@SpringBootApplication
@EnableScheduling
public class RailwayInfrastructureApplication {

    public static void main(String[] args) {
        SpringApplication.run(RailwayInfrastructureApplication.class, args);
    }
}

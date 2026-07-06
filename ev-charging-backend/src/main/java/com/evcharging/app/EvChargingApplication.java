package com.evcharging.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class EvChargingApplication {
    public static void main(String[] args) {
        SpringApplication.run(EvChargingApplication.class, args);
        System.out.println("🚀 EV Charging Backend Prototype Started Successfully!");
    }
}
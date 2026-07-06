package com.evcharging.app.config;

import com.evcharging.app.domain.dto.AdminCreateRequest;
import com.evcharging.app.repository.AdminUserRepository;
import com.evcharging.app.service.AdminUserService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AdminBootstrapInitializer {

    @Bean
    public CommandLineRunner ensureBootstrapAdmin(AdminUserRepository adminUserRepository,
                                                  AdminUserService adminUserService,
                                                  AuthProperties authProperties) {
        return args -> adminUserRepository.findByUsername(authProperties.getAdmin().getBootstrapUsername())
                .orElseGet(() -> {
                    AdminCreateRequest request = new AdminCreateRequest();
                    request.setUsername(authProperties.getAdmin().getBootstrapUsername());
                    request.setPassword(authProperties.getAdmin().getBootstrapPassword());
                    request.setDisplayName(authProperties.getAdmin().getBootstrapDisplayName());
                    request.setRoleCode(authProperties.getAdmin().getBootstrapRoleCode());
                    return adminUserService.createAdmin(request);
                });
    }
}

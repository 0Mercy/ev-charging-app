package com.evcharging.app.service;

import com.evcharging.app.domain.dto.AdminCreateRequest;
import com.evcharging.app.domain.dto.AdminProfile;
import com.evcharging.app.domain.entity.AdminUser;
import com.evcharging.app.repository.AdminUserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AdminUserService {

    public static final List<String> SUPPORTED_ROLES = List.of("SUPER_ADMIN", "OPS", "FINANCE", "CSR");

    private final AdminUserRepository adminUserRepository;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AdminUserService(AdminUserRepository adminUserRepository) {
        this.adminUserRepository = adminUserRepository;
    }

    @Transactional
    public AdminUser createAdmin(AdminCreateRequest request) {
        validateCreateRequest(request);
        adminUserRepository.findByUsername(request.getUsername()).ifPresent(existing -> {
            throw new RuntimeException("管理员用户名已存在");
        });

        AdminUser adminUser = new AdminUser();
        adminUser.setUsername(request.getUsername().trim());
        adminUser.setDisplayName(request.getDisplayName().trim());
        adminUser.setRoleCode(request.getRoleCode().trim());
        adminUser.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        adminUser.setStatus(0);
        adminUser.setCreateTime(LocalDateTime.now());
        return adminUserRepository.save(adminUser);
    }

    public AdminProfile login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new RuntimeException("用户名和密码不能为空");
        }

        AdminUser adminUser = adminUserRepository.findByUsername(username.trim())
                .orElseThrow(() -> new RuntimeException("管理员账号不存在"));

        if (adminUser.getStatus() != null && adminUser.getStatus() != 0) {
            throw new RuntimeException("管理员账号已禁用");
        }
        if (!passwordEncoder.matches(password, adminUser.getPasswordHash())) {
            throw new RuntimeException("管理员密码错误");
        }

        adminUser.setLastLoginTime(LocalDateTime.now());
        adminUserRepository.save(adminUser);
        return toProfile(adminUser);
    }

    public Page<AdminUser> listAdmins(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createTime"));
        return adminUserRepository.findAll(pageable);
    }

    public AdminUser getAdminById(Long adminId) {
        return adminUserRepository.findById(adminId)
                .orElseThrow(() -> new RuntimeException("管理员不存在"));
    }

    @Transactional
    public AdminUser updateStatus(Long adminId, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new RuntimeException("管理员状态非法");
        }
        AdminUser adminUser = getAdminById(adminId);
        adminUser.setStatus(status);
        return adminUserRepository.save(adminUser);
    }

    @Transactional
    public AdminUser resetPassword(Long adminId, String newPassword) {
        if (newPassword == null || newPassword.length() < 8) {
            throw new RuntimeException("新密码至少 8 位");
        }
        AdminUser adminUser = getAdminById(adminId);
        adminUser.setPasswordHash(passwordEncoder.encode(newPassword));
        return adminUserRepository.save(adminUser);
    }

    public AdminProfile toProfile(AdminUser adminUser) {
        return new AdminProfile(
                adminUser.getId(),
                adminUser.getUsername(),
                adminUser.getDisplayName(),
                adminUser.getRoleCode()
        );
    }

    private void validateCreateRequest(AdminCreateRequest request) {
        if (request.getUsername() == null || request.getUsername().isBlank()) {
            throw new RuntimeException("管理员用户名不能为空");
        }
        if (request.getPassword() == null || request.getPassword().length() < 8) {
            throw new RuntimeException("管理员密码至少 8 位");
        }
        if (request.getDisplayName() == null || request.getDisplayName().isBlank()) {
            throw new RuntimeException("管理员显示名不能为空");
        }
        if (request.getRoleCode() == null || !SUPPORTED_ROLES.contains(request.getRoleCode().trim())) {
            throw new RuntimeException("管理员角色非法");
        }
    }
}

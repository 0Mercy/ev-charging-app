package com.evcharging.app.config;

import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.dto.AdminProfile;
import com.evcharging.app.service.AdminTokenService;
import com.evcharging.app.service.TokenService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final TokenService tokenService;
    private final AdminTokenService adminTokenService;
    private final ObjectMapper objectMapper;

    public AuthInterceptor(TokenService tokenService, AdminTokenService adminTokenService, ObjectMapper objectMapper) {
        this.tokenService = tokenService;
        this.adminTokenService = adminTokenService;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (isPublicRequest(request)) {
            return true;
        }

        if (request.getRequestURI().startsWith("/api/admin") || isAdminManagedRequest(request)) {
            return validateAdminRequest(request, response);
        }

        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            writeUnauthorized(response, "缺少登录凭证");
            return false;
        }

        try {
            Long userId = tokenService.verifyAndGetUserId(authorization.substring("Bearer ".length()).trim());
            request.setAttribute(AuthContext.CURRENT_USER_ID, userId);
            return true;
        } catch (Exception e) {
            writeUnauthorized(response, e.getMessage());
            return false;
        }
    }

    private boolean isPublicRequest(HttpServletRequest request) {
        String method = request.getMethod();
        String path = request.getRequestURI();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            return true;
        }
        if (path.startsWith("/actuator") || path.startsWith("/h2-console")) {
            return true;
        }
        if (path.equals("/api/user/login")) {
            return true;
        }
        if (path.equals("/api/admin/login")) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method)) {
            return path.equals("/api/station/list")
                    || isPublicStationDetail(path)
                    || path.matches("^/api/station/[^/]+/(piles|reviews|rating)$")
                    || path.equals("/api/charge/piles")
                    || path.startsWith("/api/charge/pile/");
        }
        return false;
    }

    private boolean isPublicStationDetail(String path) {
        if (!path.matches("^/api/station/[^/]+$")) {
            return false;
        }
        return !path.equals("/api/station/favorites");
    }

    private boolean isAdminManagedRequest(HttpServletRequest request) {
        String method = request.getMethod();
        String path = request.getRequestURI();

        if ("POST".equalsIgnoreCase(method) && path.equals("/api/station")) {
            return true;
        }
        if (("PUT".equalsIgnoreCase(method) || "DELETE".equalsIgnoreCase(method))
                && path.matches("^/api/station/[^/]+$")) {
            return true;
        }
        if ("POST".equalsIgnoreCase(method) && path.equals("/api/station/pile")) {
            return true;
        }
        if ("PUT".equalsIgnoreCase(method) && path.equals("/api/station/piles/status")) {
            return true;
        }
        return "PUT".equalsIgnoreCase(method) && path.matches("^/api/station/pile/[^/]+/status$");
    }

    private boolean validateAdminRequest(HttpServletRequest request, HttpServletResponse response) throws Exception {
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            writeUnauthorized(response, "缺少管理员登录凭证");
            return false;
        }
        try {
            AdminProfile profile = adminTokenService.verify(authorization.substring("Bearer ".length()).trim());
            request.setAttribute(AdminAuthContext.CURRENT_ADMIN, profile);
            return true;
        } catch (Exception e) {
            writeUnauthorized(response, e.getMessage());
            return false;
        }
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws Exception {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(
                ApiResult.fail(401, AdminErrorCode.ADMIN_AUTH_REQUIRED, message)
        ));
    }
}

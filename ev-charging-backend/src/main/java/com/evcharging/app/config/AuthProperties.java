package com.evcharging.app.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "evcharging.auth")
public class AuthProperties {

    /**
     * HMAC secret used to sign application access tokens.
     */
    private String tokenSecret = "dev-only-change-me-please-use-env";

    /**
     * Access token TTL in seconds.
     */
    private long tokenTtlSeconds = 604800;

    private Wechat wechat = new Wechat();

    private Admin admin = new Admin();

    @Data
    public static class Wechat {
        private String appId = "";
        private String secret = "";
        private String phoneNumberMock = "13800138000";

        /**
         * Allows local development without real WeChat credentials.
         */
        private boolean mockEnabled = false;
    }

    @Data
    public static class Admin {
        private String bootstrapUsername = "superadmin";
        private String bootstrapPassword = "Admin@123456";
        private String bootstrapDisplayName = "系统管理员";
        private String bootstrapRoleCode = "SUPER_ADMIN";
    }
}

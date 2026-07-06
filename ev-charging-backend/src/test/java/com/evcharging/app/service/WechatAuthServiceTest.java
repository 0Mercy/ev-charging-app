package com.evcharging.app.service;

import com.evcharging.app.config.AuthProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WechatAuthServiceTest {

    @Test
    @DisplayName("Mock login returns a local development session without WeChat credentials")
    void exchangeCodeReturnsMockSessionWhenMockEnabled() {
        AuthProperties authProperties = new AuthProperties();
        authProperties.getWechat().setMockEnabled(true);

        WechatAuthService service = new WechatAuthService(authProperties);

        WechatAuthService.WechatSession session = service.exchangeCode("dev-code");

        assertEquals("dev_openid_local_user", session.openId());
        assertEquals("dev_session_key", session.sessionKey());
    }
}

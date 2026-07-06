package com.evcharging.app.service;

import com.evcharging.app.config.AuthProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class WechatAuthService {

    private static final String CODE2SESSION_URL = "https://api.weixin.qq.com/sns/jscode2session";
    private static final String PHONE_NUMBER_URL = "https://api.weixin.qq.com/wxa/business/getuserphonenumber";

    private final AuthProperties authProperties;
    private final RestTemplate restTemplate = new RestTemplate();

    public WechatAuthService(AuthProperties authProperties) {
        this.authProperties = authProperties;
    }

    public WechatSession exchangeCode(String code) {
        AuthProperties.Wechat wechat = authProperties.getWechat();
        if (wechat.isMockEnabled()) {
            return mockSession(code);
        }

        if (wechat.getAppId() == null || wechat.getAppId().isBlank()
                || wechat.getSecret() == null || wechat.getSecret().isBlank()) {
            throw new RuntimeException("未配置微信小程序 appId/secret，无法完成登录");
        }

        String url = UriComponentsBuilder.fromHttpUrl(CODE2SESSION_URL)
                .queryParam("appid", wechat.getAppId())
                .queryParam("secret", wechat.getSecret())
                .queryParam("js_code", code)
                .queryParam("grant_type", "authorization_code")
                .build()
                .toUriString();

        WechatCode2SessionResponse response = restTemplate.getForObject(url, WechatCode2SessionResponse.class);
        if (response == null) {
            throw new RuntimeException("微信登录服务无响应");
        }
        if (response.getErrcode() != null && response.getErrcode() != 0) {
            throw new RuntimeException("微信登录失败: " + response.getErrmsg());
        }
        if (response.getOpenid() == null || response.getOpenid().isBlank()) {
            throw new RuntimeException("微信登录失败: 未返回 openId");
        }

        return new WechatSession(response.getOpenid(), response.getSessionKey(), response.getUnionid());
    }

    public String exchangePhoneNumber(String code, String accessToken) {
        AuthProperties.Wechat wechat = authProperties.getWechat();
        if (wechat.isMockEnabled()) {
            return wechat.getPhoneNumberMock();
        }
        if (code == null || code.isBlank()) {
            throw new RuntimeException("手机号绑定 code 不能为空");
        }
        if (accessToken == null || accessToken.isBlank()) {
            throw new RuntimeException("微信 access_token 获取失败");
        }

        String url = UriComponentsBuilder.fromHttpUrl(PHONE_NUMBER_URL)
                .queryParam("access_token", accessToken)
                .build()
                .toUriString();

        PhoneNumberRequest request = new PhoneNumberRequest();
        request.setCode(code);
        PhoneNumberResponse response = restTemplate.postForObject(url, request, PhoneNumberResponse.class);
        if (response == null) {
            throw new RuntimeException("微信手机号服务无响应");
        }
        if (response.getErrcode() != null && response.getErrcode() != 0) {
            throw new RuntimeException("微信手机号获取失败: " + response.getErrmsg());
        }
        if (response.getPhoneInfo() == null || response.getPhoneInfo().getPhoneNumber() == null
                || response.getPhoneInfo().getPhoneNumber().isBlank()) {
            throw new RuntimeException("微信手机号获取失败: 未返回手机号");
        }
        return response.getPhoneInfo().getPhoneNumber();
    }

    public String getAccessToken() {
        AuthProperties.Wechat wechat = authProperties.getWechat();
        if (wechat.isMockEnabled()) {
            return "dev_access_token";
        }
        if (wechat.getAppId() == null || wechat.getAppId().isBlank()
                || wechat.getSecret() == null || wechat.getSecret().isBlank()) {
            throw new RuntimeException("未配置微信小程序 appId/secret，无法获取 access_token");
        }

        String url = UriComponentsBuilder.fromHttpUrl("https://api.weixin.qq.com/cgi-bin/token")
                .queryParam("grant_type", "client_credential")
                .queryParam("appid", wechat.getAppId())
                .queryParam("secret", wechat.getSecret())
                .build()
                .toUriString();

        AccessTokenResponse response = restTemplate.getForObject(url, AccessTokenResponse.class);
        if (response == null) {
            throw new RuntimeException("微信 access_token 服务无响应");
        }
        if (response.getErrcode() != null && response.getErrcode() != 0) {
            throw new RuntimeException("微信 access_token 获取失败: " + response.getErrmsg());
        }
        if (response.getAccessToken() == null || response.getAccessToken().isBlank()) {
            throw new RuntimeException("微信 access_token 获取失败");
        }
        return response.getAccessToken();
    }

    private WechatSession mockSession(String code) {
        return new WechatSession("dev_openid_local_user", "dev_session_key", null);
    }

    public record WechatSession(String openId, String sessionKey, String unionId) {
    }

    @Data
    private static class WechatCode2SessionResponse {
        private String openid;

        @JsonProperty("session_key")
        private String sessionKey;

        private String unionid;
        private Integer errcode;
        private String errmsg;
    }

    @Data
    private static class AccessTokenResponse {
        @JsonProperty("access_token")
        private String accessToken;

        @JsonProperty("expires_in")
        private Integer expiresIn;

        private Integer errcode;
        private String errmsg;
    }

    @Data
    private static class PhoneNumberRequest {
        private String code;
    }

    @Data
    private static class PhoneNumberResponse {
        private PhoneInfo phoneInfo;
        private Integer errcode;
        private String errmsg;
    }

    @Data
    private static class PhoneInfo {
        @JsonProperty("phoneNumber")
        private String phoneNumber;

        @JsonProperty("purePhoneNumber")
        private String purePhoneNumber;

        @JsonProperty("countryCode")
        private String countryCode;
    }
}

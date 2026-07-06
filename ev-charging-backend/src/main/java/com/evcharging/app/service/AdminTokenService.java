package com.evcharging.app.service;

import com.evcharging.app.config.AuthProperties;
import com.evcharging.app.domain.dto.AdminProfile;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AdminTokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    private final AuthProperties authProperties;
    private final ObjectMapper objectMapper;

    public AdminTokenService(AuthProperties authProperties, ObjectMapper objectMapper) {
        this.authProperties = authProperties;
        this.objectMapper = objectMapper;
    }

    public String createToken(AdminProfile profile) {
        long now = Instant.now().getEpochSecond();
        long exp = now + authProperties.getTokenTtlSeconds();

        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", "HS256");
        header.put("typ", "JWT");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", profile.getId());
        payload.put("username", profile.getUsername());
        payload.put("displayName", profile.getDisplayName());
        payload.put("roleCode", profile.getRoleCode());
        payload.put("kind", "admin");
        payload.put("iat", now);
        payload.put("exp", exp);

        try {
            String headerPart = encodeJson(header);
            String payloadPart = encodeJson(payload);
            String signingInput = headerPart + "." + payloadPart;
            return signingInput + "." + sign(signingInput);
        } catch (Exception e) {
            throw new IllegalStateException("管理员 Token 创建失败", e);
        }
    }

    public AdminProfile verify(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                throw new RuntimeException("管理员 Token 格式错误");
            }

            String signingInput = parts[0] + "." + parts[1];
            String expected = sign(signingInput);
            if (!constantTimeEquals(expected, parts[2])) {
                throw new RuntimeException("管理员 Token 签名无效");
            }

            Map<String, Object> payload = objectMapper.readValue(
                    URL_DECODER.decode(parts[1]),
                    new TypeReference<Map<String, Object>>() {}
            );

            long exp = ((Number) payload.get("exp")).longValue();
            if (Instant.now().getEpochSecond() >= exp) {
                throw new RuntimeException("管理员 Token 已过期");
            }
            if (!"admin".equals(payload.get("kind"))) {
                throw new RuntimeException("管理员 Token 类型错误");
            }

            return new AdminProfile(
                    ((Number) payload.get("sub")).longValue(),
                    (String) payload.get("username"),
                    (String) payload.get("displayName"),
                    (String) payload.get("roleCode")
            );
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("管理员 Token 校验失败", e);
        }
    }

    public long getTtlSeconds() {
        return authProperties.getTokenTtlSeconds();
    }

    private String encodeJson(Map<String, Object> value) throws Exception {
        return URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(value));
    }

    private String sign(String signingInput) throws Exception {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(new SecretKeySpec(
                authProperties.getTokenSecret().getBytes(StandardCharsets.UTF_8),
                HMAC_ALGORITHM
        ));
        return URL_ENCODER.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));
    }

    private boolean constantTimeEquals(String a, String b) {
        byte[] left = a.getBytes(StandardCharsets.UTF_8);
        byte[] right = b.getBytes(StandardCharsets.UTF_8);
        if (left.length != right.length) {
            return false;
        }
        int result = 0;
        for (int i = 0; i < left.length; i++) {
            result |= left[i] ^ right[i];
        }
        return result == 0;
    }
}

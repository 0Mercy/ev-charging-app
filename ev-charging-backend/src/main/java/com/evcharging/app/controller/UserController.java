package com.evcharging.app.controller;

import com.evcharging.app.config.AuthContext;
import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.dto.LoginRequest;
import com.evcharging.app.domain.dto.LoginResponse;
import com.evcharging.app.domain.dto.PhoneBindRequest;
import com.evcharging.app.domain.dto.PhoneBindResponse;
import com.evcharging.app.domain.entity.User;
import com.evcharging.app.service.TokenService;
import com.evcharging.app.service.UserService;
import com.evcharging.app.service.WechatAuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/user")
public class UserController {

    private final UserService userService;
    private final WechatAuthService wechatAuthService;
    private final TokenService tokenService;

    public UserController(UserService userService,
                          WechatAuthService wechatAuthService,
                          TokenService tokenService) {
        this.userService = userService;
        this.wechatAuthService = wechatAuthService;
        this.tokenService = tokenService;
    }

    @PostMapping("/login")
    public ApiResult<LoginResponse> login(@RequestBody LoginRequest request) {
        if (request.getCode() == null || request.getCode().isBlank()) {
            return ApiResult.fail("微信登录 code 不能为空");
        }

        WechatAuthService.WechatSession session = wechatAuthService.exchangeCode(request.getCode());
        UserService.LoginUserResult loginResult = userService.loginByOpenId(
                session.openId(),
                request.getNickname(),
                request.getAvatarUrl()
        );
        String token = tokenService.createToken(loginResult.user().getId());
        return ApiResult.ok(new LoginResponse(
                token,
                tokenService.getTtlSeconds(),
                loginResult.user(),
                loginResult.newUser()
        ));
    }

    @GetMapping("/me")
    public ApiResult<User> me(HttpServletRequest request) {
        Long userId = AuthContext.currentUserId(request);
        return ApiResult.ok(userService.getUserById(userId));
    }

    @GetMapping("/{userId}")
    public ApiResult<User> getUser(@PathVariable Long userId, HttpServletRequest request) {
        Long currentUserId = AuthContext.currentUserId(request);
        if (!currentUserId.equals(userId)) {
            return ApiResult.fail(403, "无权访问其他用户信息");
        }
        return ApiResult.ok(userService.getUserById(currentUserId));
    }

    @PostMapping("/recharge")
    public ApiResult<User> recharge(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Long userId = AuthContext.currentUserId(request);
        BigDecimal amount = new BigDecimal(body.get("amount").toString());
        try {
            return ApiResult.ok(userService.recharge(userId, amount));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @PostMapping("/bind-phone")
    public ApiResult<PhoneBindResponse> bindPhone(@RequestBody PhoneBindRequest requestBody,
                                                  HttpServletRequest request) {
        Long userId = AuthContext.currentUserId(request);
        try {
            String accessToken = wechatAuthService.getAccessToken();
            String phoneNumber = wechatAuthService.exchangePhoneNumber(requestBody.getCode(), accessToken);
            User user = userService.bindPhone(userId, phoneNumber);
            return ApiResult.ok(new PhoneBindResponse(phoneNumber, user));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }
}

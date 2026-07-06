package com.evcharging.app.domain.dto;

import com.evcharging.app.domain.entity.User;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class LoginResponse {
    private String token;
    private long expiresIn;
    private User user;
    private boolean newUser;
}

package com.evcharging.app.domain.dto;

import lombok.Data;

@Data
public class AdminCreateRequest {
    private String username;
    private String password;
    private String displayName;
    private String roleCode;
}

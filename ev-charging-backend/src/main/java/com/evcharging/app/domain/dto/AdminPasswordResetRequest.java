package com.evcharging.app.domain.dto;

import lombok.Data;

@Data
public class AdminPasswordResetRequest {
    private String newPassword;
}

package com.evcharging.app.domain.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class AdminProfile {
    private Long id;
    private String username;
    private String displayName;
    private String roleCode;
}

package com.evcharging.app.domain.dto;

import com.evcharging.app.domain.entity.User;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class PhoneBindResponse {
    private String phoneNumber;
    private User user;
}

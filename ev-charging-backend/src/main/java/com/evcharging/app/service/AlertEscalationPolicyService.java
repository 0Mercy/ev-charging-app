package com.evcharging.app.service;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AlertEscalationPolicyService {

    private static final int DEFAULT_OVERDUE_HOURS = 2;
    private static final int DEFAULT_FOLLOW_UP_ESCALATION_THRESHOLD = 2;

    private final Object lock = new Object();

    private boolean autoEscalationEnabled = true;
    private int overdueHours = DEFAULT_OVERDUE_HOURS;
    private int followUpEscalationThreshold = DEFAULT_FOLLOW_UP_ESCALATION_THRESHOLD;
    private String updatedBy = "SYSTEM_DEFAULT";
    private LocalDateTime updatedTime = LocalDateTime.now();

    public Map<String, Object> getPolicy() {
        synchronized (lock) {
            return buildPolicyView();
        }
    }

    public Map<String, Object> updatePolicy(boolean autoEscalationEnabled,
                                            int overdueHours,
                                            int followUpEscalationThreshold,
                                            String operator) {
        synchronized (lock) {
            this.autoEscalationEnabled = autoEscalationEnabled;
            this.overdueHours = overdueHours;
            this.followUpEscalationThreshold = followUpEscalationThreshold;
            this.updatedBy = operator == null || operator.isBlank() ? "SYSTEM_DEFAULT" : operator;
            this.updatedTime = LocalDateTime.now();
            return buildPolicyView();
        }
    }

    public boolean isAutoEscalationEnabled() {
        synchronized (lock) {
            return autoEscalationEnabled;
        }
    }

    public int getOverdueHours() {
        synchronized (lock) {
            return overdueHours;
        }
    }

    public int getFollowUpEscalationThreshold() {
        synchronized (lock) {
            return followUpEscalationThreshold;
        }
    }

    private Map<String, Object> buildPolicyView() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("autoEscalationEnabled", autoEscalationEnabled);
        result.put("overdueHours", overdueHours);
        result.put("followUpEscalationThreshold", followUpEscalationThreshold);
        result.put("updatedBy", updatedBy);
        result.put("updatedTime", updatedTime);
        return result;
    }
}

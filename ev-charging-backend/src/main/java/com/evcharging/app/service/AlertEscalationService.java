package com.evcharging.app.service;

import com.evcharging.app.domain.entity.AlertRecord;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class AlertEscalationService {

    private static final String SYSTEM_ESCALATION_OPERATOR = "SYSTEM_AUTO_ESCALATE";
    private static final String SYSTEM_ESCALATION_NOTE = "系统自动升级：告警超时未处理，已自动通知值班管理员跟进。";

    private final AlertService alertService;
    private final AlertEscalationPolicyService alertEscalationPolicyService;
    private final NotificationService notificationService;

    public AlertEscalationService(AlertService alertService,
                                  AlertEscalationPolicyService alertEscalationPolicyService,
                                  NotificationService notificationService) {
        this.alertService = alertService;
        this.alertEscalationPolicyService = alertEscalationPolicyService;
        this.notificationService = notificationService;
    }

    @Scheduled(fixedRate = 600000)
    @Transactional
    public void autoEscalateOverdueAlerts() {
        if (!alertEscalationPolicyService.isAutoEscalationEnabled()) {
            return;
        }
        Map<String, Object> result = alertService.autoEscalateOverdueAlerts(
                SYSTEM_ESCALATION_OPERATOR,
                SYSTEM_ESCALATION_NOTE,
                false
        );
        int escalatedCount = Number.class.cast(result.getOrDefault("escalatedCount", 0)).intValue();
        if (escalatedCount <= 0) {
            return;
        }

        List<Long> escalatedIds = ((List<?>) result.getOrDefault("escalatedIds", List.of())).stream()
                .map(id -> Long.valueOf(String.valueOf(id)))
                .toList();
        List<AlertRecord> alerts = alertService.getAlertsByIds(escalatedIds);
        Map<String, Object> notificationResult = notificationService.notifyAdminAlertBatchFollowUp(
                alerts,
                "系统自动升级",
                SYSTEM_ESCALATION_NOTE
        );
        System.out.println("[AlertEscalation] auto escalated " + escalatedCount
                + " alerts, notified " + notificationResult.getOrDefault("recipientCount", 0) + " admins.");
    }
}

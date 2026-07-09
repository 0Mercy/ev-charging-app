package com.evcharging.app.controller;

import com.evcharging.app.config.AdminAuthContext;
import com.evcharging.app.config.AdminBadRequestException;
import com.evcharging.app.config.AdminErrorCode;
import com.evcharging.app.config.AdminRoleGuard;
import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.dto.AdminProfile;
import com.evcharging.app.domain.entity.AdminNotification;
import com.evcharging.app.domain.entity.AdminUser;
import com.evcharging.app.domain.entity.AlertRecord;
import com.evcharging.app.domain.entity.ChargingPile;
import com.evcharging.app.domain.entity.PricingRule;
import com.evcharging.app.repository.AdminUserRepository;
import com.evcharging.app.repository.ChargingOrderRepository;
import com.evcharging.app.repository.ChargingPileRepository;
import com.evcharging.app.repository.PricingRuleRepository;
import com.evcharging.app.service.AdminAuditService;
import com.evcharging.app.service.AdminRequestValidator;
import com.evcharging.app.service.AlertEscalationPolicyService;
import com.evcharging.app.service.AlertService;
import com.evcharging.app.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    @Autowired
    private ChargingPileRepository pileRepository;

    @Autowired
    private ChargingOrderRepository orderRepository;

    @Autowired
    private PricingRuleRepository pricingRuleRepository;

    @Autowired
    private AlertService alertService;

    @Autowired
    private AdminAuditService adminAuditService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private AlertEscalationPolicyService alertEscalationPolicyService;

    /**
     * 运营数据看板: 今日订单数、今日营收、桩状态统计
     */
    @GetMapping("/dashboard")
    public ApiResult<Map<String, Object>> dashboard(HttpServletRequest request) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "OPS", "FINANCE", "CSR");
            LocalDateTime todayStart = LocalDate.now().atStartOfDay();
            LocalDateTime todayEnd = todayStart.plusDays(1);

            long todayOrders = orderRepository.countByDateRange(todayStart, todayEnd);
            BigDecimal todayRevenue = orderRepository.sumRevenueByDateRange(todayStart, todayEnd);

            List<ChargingPile> allPiles = pileRepository.findAll();
            long idle = allPiles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 0).count();
            long charging = allPiles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 1).count();
            long fault = allPiles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 2).count();
            long offline = allPiles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 3).count();

            Map<String, Object> data = new HashMap<>();
            data.put("todayOrders", todayOrders);
            data.put("todayRevenue", todayRevenue);
            data.put("totalPiles", allPiles.size());
            data.put("idlePiles", idle);
            data.put("chargingPiles", charging);
            data.put("faultPiles", fault);
            data.put("offlinePiles", offline);

            return ApiResult.ok(data);
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    // ========== 计费规则管理 ==========

    /**
     * 获取某站点的计费规则
     */
    @GetMapping("/pricing/{stationId}")
    public ApiResult<List<PricingRule>> getPricingRules(@PathVariable String stationId,
                                                        HttpServletRequest request) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "OPS");
            return ApiResult.ok(pricingRuleRepository.findByStationId(stationId));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    /**
     * 新增计费规则
     */
    @PostMapping("/pricing")
    public ApiResult<PricingRule> addPricingRule(@RequestBody PricingRule rule,
                                                 HttpServletRequest request) {
        try {
            AdminProfile admin = AdminAuthContext.currentAdmin(request);
            AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS");
            if (rule.getStationId() == null || rule.getStationId().isBlank()) {
                return ApiResult.fail("站点编号不能为空");
            }
            if (rule.getPeriodName() == null || rule.getPeriodName().isBlank()) {
                return ApiResult.fail("时段类型不能为空");
            }
            if (rule.getStartHour() == null || rule.getStartHour() < 0 || rule.getStartHour() > 23) {
                return ApiResult.fail("开始小时必须在 0-23 之间");
            }
            if (rule.getEndHour() == null || rule.getEndHour() < 0 || rule.getEndHour() > 23) {
                return ApiResult.fail("结束小时必须在 0-23 之间");
            }
            if (rule.getStartHour().equals(rule.getEndHour())) {
                return ApiResult.fail("开始小时和结束小时不能相同");
            }
            if (rule.getPricePerKwh() == null || rule.getPricePerKwh().compareTo(BigDecimal.ZERO) <= 0) {
                return ApiResult.fail("电价必须大于 0");
            }
            PricingRule saved = pricingRuleRepository.save(rule);
            adminAuditService.log(
                    admin,
                    "ADD_PRICING_RULE",
                    "PRICING_RULE",
                    String.valueOf(saved.getId()),
                    Map.of(
                            "stationId", saved.getStationId(),
                            "periodName", saved.getPeriodName(),
                            "startHour", saved.getStartHour(),
                            "endHour", saved.getEndHour(),
                            "pricePerKwh", saved.getPricePerKwh()
                    ),
                    request.getRemoteAddr()
            );
            return ApiResult.ok(saved);
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    /**
     * 删除计费规则
     */
    @DeleteMapping("/pricing/{ruleId}")
    public ApiResult<Void> deletePricingRule(@PathVariable Long ruleId,
                                             HttpServletRequest request) {
        try {
            AdminProfile admin = AdminAuthContext.currentAdmin(request);
            AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS");
            PricingRule rule = pricingRuleRepository.findById(ruleId)
                    .orElseThrow(() -> new RuntimeException("计费规则不存在"));
            pricingRuleRepository.deleteById(ruleId);
            adminAuditService.log(
                    admin,
                    "DELETE_PRICING_RULE",
                    "PRICING_RULE",
                    String.valueOf(ruleId),
                    Map.of(
                            "stationId", rule.getStationId(),
                            "periodName", rule.getPeriodName(),
                            "startHour", rule.getStartHour(),
                            "endHour", rule.getEndHour()
                    ),
                    request.getRemoteAddr()
            );
            return ApiResult.ok();
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    // ========== 告警管理 ==========

    /**
     * 获取告警列表
     */
    @GetMapping("/alerts")
    public ApiResult<List<AlertRecord>> getAlerts(@RequestParam(required = false) Boolean resolved,
                                                  @RequestParam(required = false) String alertType,
                                                  @RequestParam(required = false) String pileId,
                                                  @RequestParam(required = false) String stage,
                                                  @RequestParam(required = false) String assignedTo,
                                                  @RequestParam(required = false) Boolean unassigned,
                                                  HttpServletRequest request) {
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "OPS", "CSR");
        if (alertType != null && !alertType.isBlank()) {
            AdminRequestValidator.validateAlertType(alertType);
        }
        AdminRequestValidator.validateAlertStage(stage);
        return ApiResult.ok(alertService.getAlerts(resolved, alertType, pileId, stage, assignedTo, unassigned));
    }

    @GetMapping("/alerts/summary")
    public ApiResult<Map<String, Object>> getAlertSummary(HttpServletRequest request) {
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "OPS", "CSR");
        return ApiResult.ok(alertService.getAlertSummary());
    }

    @GetMapping("/alerts/handlers")
    public ApiResult<List<Map<String, Object>>> getAlertHandlers(HttpServletRequest request) {
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "OPS", "CSR");
        return ApiResult.ok(notificationService.getActiveAlertHandlers().stream()
                .map(admin -> Map.<String, Object>of(
                        "id", admin.getId(),
                        "username", admin.getUsername(),
                        "displayName", admin.getDisplayName(),
                        "roleCode", admin.getRoleCode()
                ))
                .toList());
    }

    @GetMapping("/alerts/escalation-policy")
    public ApiResult<Map<String, Object>> getAlertEscalationPolicy(HttpServletRequest request) {
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "OPS", "CSR");
        return ApiResult.ok(alertEscalationPolicyService.getPolicy());
    }

    @GetMapping("/notifications/summary")
    public ApiResult<Map<String, Object>> getNotificationSummary(HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");
        return ApiResult.ok(notificationService.getAdminNotificationSummary(admin.getId()));
    }

    @GetMapping("/notifications")
    public ApiResult<Map<String, Object>> getNotifications(@RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "10") int size,
                                                           @RequestParam(required = false) String category,
                                                           @RequestParam(required = false) Boolean read,
                                                           HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");
        return ApiResult.ok(notificationService.getAdminNotifications(admin.getId(), category, read, page, size));
    }

    @PostMapping("/notifications/{notificationId}/read")
    public ApiResult<AdminNotification> markNotificationRead(@PathVariable Long notificationId,
                                                             HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");
        AdminRequestValidator.validatePositiveId(notificationId, "通知编号");
        return ApiResult.ok(notificationService.markAdminNotificationRead(notificationId, admin.getId()));
    }

    @PostMapping("/notifications/read-all")
    public ApiResult<Map<String, Object>> markAllNotificationsRead(HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");
        return ApiResult.ok(notificationService.markAllAdminNotificationsRead(admin.getId()));
    }

    @PutMapping("/alerts/escalation-policy")
    public ApiResult<Map<String, Object>> updateAlertEscalationPolicy(@RequestBody(required = false) Map<String, Object> requestBody,
                                                                      HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS");

        boolean autoEscalationEnabled = parseBooleanSetting(
                requestBody == null ? null : requestBody.get("autoEscalationEnabled"),
                "自动升级开关"
        );
        int overdueHours = parseIntegerSetting(
                requestBody == null ? null : requestBody.get("overdueHours"),
                "超时阈值（小时）"
        );
        int followUpEscalationThreshold = parseIntegerSetting(
                requestBody == null ? null : requestBody.get("followUpEscalationThreshold"),
                "升级催办阈值"
        );

        AdminRequestValidator.validateAlertEscalationPolicy(overdueHours, followUpEscalationThreshold);
        Map<String, Object> result = alertEscalationPolicyService.updatePolicy(
                autoEscalationEnabled,
                overdueHours,
                followUpEscalationThreshold,
                admin.getUsername()
        );

        adminAuditService.log(
                admin,
                "UPDATE_ALERT_ESCALATION_POLICY",
                "ALERT_ESCALATION_POLICY",
                "default",
                Map.of(
                        "autoEscalationEnabled", autoEscalationEnabled,
                        "overdueHours", overdueHours,
                        "followUpEscalationThreshold", followUpEscalationThreshold
                ),
                request.getRemoteAddr()
        );
        return ApiResult.ok(result);
    }

    @PostMapping("/alerts/mock")
    public ApiResult<AlertRecord> createMockAlert(@RequestBody Map<String, String> requestBody,
                                                  HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");

        if (requestBody == null) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_REQUEST, "缺少告警演示参数");
        }
        String pileId = requestBody.get("pileId");
        String alertType = requestBody.get("alertType");
        String message = requestBody.get("message");
        if (pileId == null || pileId.isBlank()) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_PILE_ID_REQUIRED, "充电桩编号不能为空");
        }
        if (!pileRepository.existsById(pileId)) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_PILE_NOT_FOUND, "充电桩不存在");
        }
        AdminRequestValidator.validateAlertType(alertType);
        if (message == null || message.isBlank()) {
            message = "演示告警：" + pileId + " 发生 " + alertType + " 异常，请值班人员及时跟进。";
        }

        AlertRecord alert = alertService.createAlert(pileId, alertType, message);
        adminAuditService.log(
                admin,
                "CREATE_MOCK_ALERT",
                "ALERT",
                String.valueOf(alert.getId()),
                Map.of(
                        "pileId", alert.getPileId(),
                        "alertType", alert.getAlertType(),
                        "occurrenceCount", alert.getOccurrenceCount() == null ? 1 : alert.getOccurrenceCount()
                ),
                request.getRemoteAddr()
        );
        return ApiResult.ok(alert);
    }

    /**
     * 处理告警
     */
    @PostMapping("/alerts/{alertId}/resolve")
    public ApiResult<Void> resolveAlert(@PathVariable Long alertId,
                                        @RequestBody(required = false) Map<String, String> requestBody,
                                        HttpServletRequest request) {
        String resolveNote = requestBody == null ? null : requestBody.get("resolveNote");
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");
        AdminRequestValidator.validatePositiveId(alertId, "告警编号");
        AlertRecord resolved = alertService.resolveAlert(alertId, admin.getUsername(), resolveNote);
        adminAuditService.log(
                admin,
                "RESOLVE_ALERT",
                "ALERT",
                String.valueOf(alertId),
                Map.of(
                        "pileId", resolved.getPileId(),
                        "alertType", resolved.getAlertType(),
                        "resolveNote", resolveNote == null ? "" : resolveNote
                ),
                request.getRemoteAddr()
        );
        return ApiResult.ok();
    }

    @PostMapping("/alerts/batch-resolve")
    public ApiResult<Map<String, Object>> batchResolveAlerts(@RequestBody Map<String, Object> requestBody,
                                                             HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");

        Object idsObject = requestBody == null ? null : requestBody.get("alertIds");
        List<Long> alertIds = AdminRequestValidator.parseIdList(idsObject, "请选择需要处理的告警");
        String resolveNote = requestBody == null || requestBody.get("resolveNote") == null
                ? null
                : String.valueOf(requestBody.get("resolveNote"));

        Map<String, Object> result = alertService.resolveAlerts(alertIds, admin.getUsername(), resolveNote);
        adminAuditService.log(
                admin,
                "BATCH_RESOLVE_ALERT",
                "ALERT",
                String.valueOf(result.get("resolvedCount")),
                Map.of(
                        "alertIds", result.get("resolvedIds"),
                        "resolveNote", resolveNote == null ? "" : resolveNote,
                        "resolvedCount", result.get("resolvedCount"),
                        "skippedResolvedCount", result.get("skippedResolvedCount"),
                        "missingCount", result.get("missingCount")
                ),
                request.getRemoteAddr()
        );
        return ApiResult.ok(result);
    }

    @PostMapping("/alerts/{alertId}/follow-up")
    public ApiResult<Map<String, Object>> followUpAlert(@PathVariable Long alertId,
                                                        @RequestBody(required = false) Map<String, String> requestBody,
                                                        HttpServletRequest request) {
        String followUpNote = requestBody == null ? null : requestBody.get("followUpNote");
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");
        AdminRequestValidator.validatePositiveId(alertId, "告警编号");
        AlertRecord followedUp = alertService.followUpAlert(alertId, admin.getUsername(), followUpNote);
        Map<String, Object> notificationResult = notificationService.notifyAdminAlertFollowUp(followedUp, admin.getUsername(), followUpNote);
        adminAuditService.log(
                admin,
                "FOLLOW_UP_ALERT",
                "ALERT",
                String.valueOf(alertId),
                Map.of(
                        "pileId", followedUp.getPileId(),
                        "alertType", followedUp.getAlertType(),
                        "followUpCount", followedUp.getFollowUpCount(),
                        "followUpNote", followUpNote == null ? "" : followUpNote,
                        "recipientCount", notificationResult.get("recipientCount"),
                        "escalated", notificationResult.get("escalated")
                ),
                request.getRemoteAddr()
        );
        return ApiResult.ok(notificationResult);
    }

    @PostMapping("/alerts/{alertId}/assign")
    public ApiResult<Map<String, Object>> assignAlert(@PathVariable Long alertId,
                                                      @RequestBody(required = false) Map<String, String> requestBody,
                                                      HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");
        AdminRequestValidator.validatePositiveId(alertId, "告警编号");

        String assignedTo = requestBody == null ? null : requestBody.get("assignedTo");
        String assignNote = requestBody == null ? null : requestBody.get("assignNote");
        AdminUser assignee = validateAlertAssignee(assignedTo);
        AlertRecord assignedAlert = alertService.assignAlert(alertId, assignee.getUsername(), assignNote);
        Map<String, Object> notificationResult = notificationService.notifyAdminAlertAssignment(
                assignedAlert,
                admin.getUsername(),
                assignee.getUsername(),
                assignNote
        );
        adminAuditService.log(
                admin,
                "ASSIGN_ALERT",
                "ALERT",
                String.valueOf(alertId),
                Map.of(
                        "pileId", assignedAlert.getPileId(),
                        "alertType", assignedAlert.getAlertType(),
                        "assignedTo", assignee.getUsername(),
                        "assignNote", assignNote == null ? "" : assignNote,
                        "recipientCount", notificationResult.get("recipientCount")
                ),
                request.getRemoteAddr()
        );
        Map<String, Object> result = new HashMap<>(notificationResult);
        result.put("assignedTo", assignee.getUsername());
        result.put("assignedDisplayName", assignee.getDisplayName());
        return ApiResult.ok(result);
    }

    @PostMapping("/alerts/batch-follow-up")
    public ApiResult<Map<String, Object>> batchFollowUpAlerts(@RequestBody Map<String, Object> requestBody,
                                                              HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");

        Object idsObject = requestBody == null ? null : requestBody.get("alertIds");
        List<Long> alertIds = AdminRequestValidator.parseIdList(idsObject, "请选择需要催办的告警");
        String followUpNote = requestBody == null || requestBody.get("followUpNote") == null
                ? null
                : String.valueOf(requestBody.get("followUpNote"));

        Map<String, Object> result = alertService.followUpAlerts(alertIds, admin.getUsername(), followUpNote);
        List<Long> followedUpIds = ((List<?>) result.get("followedUpIds")).stream()
                .map(id -> Long.valueOf(String.valueOf(id)))
                .toList();
        Map<String, Object> notificationResult = notificationService.notifyAdminAlertBatchFollowUp(
                alertService.getAlertsByIds(followedUpIds),
                admin.getUsername(),
                followUpNote
        );
        adminAuditService.log(
                admin,
                "BATCH_FOLLOW_UP_ALERT",
                "ALERT",
                String.valueOf(result.get("followedUpCount")),
                Map.of(
                        "alertIds", result.get("followedUpIds"),
                        "followUpNote", followUpNote == null ? "" : followUpNote,
                        "followedUpCount", result.get("followedUpCount"),
                        "skippedResolvedCount", result.get("skippedResolvedCount"),
                        "missingCount", result.get("missingCount"),
                        "maxFollowUpCount", result.get("maxFollowUpCount"),
                        "recipientCount", notificationResult.get("recipientCount"),
                        "escalatedCount", notificationResult.get("escalatedCount")
                ),
                request.getRemoteAddr()
        );
        result.putAll(notificationResult);
        return ApiResult.ok(result);
    }

    @PostMapping("/alerts/batch-assign")
    public ApiResult<Map<String, Object>> batchAssignAlerts(@RequestBody Map<String, Object> requestBody,
                                                            HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");

        Object idsObject = requestBody == null ? null : requestBody.get("alertIds");
        List<Long> alertIds = AdminRequestValidator.parseIdList(idsObject, "请选择需要指派的告警");
        String assignedTo = requestBody == null || requestBody.get("assignedTo") == null
                ? null
                : String.valueOf(requestBody.get("assignedTo"));
        String assignNote = requestBody == null || requestBody.get("assignNote") == null
                ? null
                : String.valueOf(requestBody.get("assignNote"));
        AdminUser assignee = validateAlertAssignee(assignedTo);

        Map<String, Object> result = alertService.assignAlerts(alertIds, assignee.getUsername(), assignNote);
        List<Long> assignedIds = ((List<?>) result.get("assignedIds")).stream()
                .map(id -> Long.valueOf(String.valueOf(id)))
                .toList();
        Map<String, Object> notificationResult = notificationService.notifyAdminAlertBatchAssignment(
                alertService.getAlertsByIds(assignedIds),
                admin.getUsername(),
                assignee.getUsername(),
                assignNote
        );
        adminAuditService.log(
                admin,
                "BATCH_ASSIGN_ALERT",
                "ALERT",
                String.valueOf(result.get("assignedCount")),
                Map.of(
                        "alertIds", result.get("assignedIds"),
                        "assignedTo", assignee.getUsername(),
                        "assignNote", assignNote == null ? "" : assignNote,
                        "assignedCount", result.get("assignedCount"),
                        "skippedResolvedCount", result.get("skippedResolvedCount"),
                        "missingCount", result.get("missingCount"),
                        "recipientCount", notificationResult.get("recipientCount")
                ),
                request.getRemoteAddr()
        );
        result.putAll(notificationResult);
        result.put("assignedDisplayName", assignee.getDisplayName());
        return ApiResult.ok(result);
    }

    @PostMapping("/alerts/auto-escalate")
    public ApiResult<Map<String, Object>> autoEscalateAlerts(HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");

        String escalationNote = "管理员手动触发自动升级：超时告警已批量通知值班管理员。";
        Map<String, Object> result = alertService.autoEscalateOverdueAlerts(admin.getUsername(), escalationNote, true);
        int escalatedCount = Number.class.cast(result.getOrDefault("escalatedCount", 0)).intValue();
        if (escalatedCount > 0) {
            List<Long> escalatedIds = ((List<?>) result.getOrDefault("escalatedIds", List.of())).stream()
                    .map(id -> Long.valueOf(String.valueOf(id)))
                    .toList();
            Map<String, Object> notificationResult = notificationService.notifyAdminAlertBatchFollowUp(
                    alertService.getAlertsByIds(escalatedIds),
                    admin.getUsername(),
                    escalationNote
            );
            result.putAll(notificationResult);
        } else {
            result.put("recipientCount", 0);
            result.put("recipientUsernames", List.of());
            result.put("escalatedCount", 0);
        }

        adminAuditService.log(
                admin,
                "AUTO_ESCALATE_ALERT",
                "ALERT",
                String.valueOf(result.get("escalatedCount")),
                Map.of(
                        "escalatedIds", result.get("escalatedIds"),
                        "escalatedCount", result.get("escalatedCount"),
                        "recipientCount", result.get("recipientCount")
                ),
                request.getRemoteAddr()
        );
        return ApiResult.ok(result);
    }

    private AdminUser validateAlertAssignee(String assignedTo) {
        if (assignedTo == null || assignedTo.isBlank()) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_REQUEST, "请选择告警责任人");
        }
        return adminUserRepository.findByUsername(assignedTo.trim())
                .filter(admin -> admin.getStatus() != null && admin.getStatus() == 0)
                .filter(admin -> "SUPER_ADMIN".equals(admin.getRoleCode())
                        || "OPS".equals(admin.getRoleCode())
                        || "CSR".equals(admin.getRoleCode()))
                .orElseThrow(() -> new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_REQUEST, "所选责任人不可用"));
    }

    private boolean parseBooleanSetting(Object rawValue, String label) {
        if (rawValue instanceof Boolean booleanValue) {
            return booleanValue;
        }
        if (rawValue == null) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_ALERT_POLICY, label + "不能为空");
        }
        String normalized = String.valueOf(rawValue).trim().toLowerCase();
        if ("true".equals(normalized)) {
            return true;
        }
        if ("false".equals(normalized)) {
            return false;
        }
        throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_ALERT_POLICY, label + "只能为 true 或 false");
    }

    private int parseIntegerSetting(Object rawValue, String label) {
        if (rawValue == null) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_ALERT_POLICY, label + "不能为空");
        }
        try {
            return Integer.parseInt(String.valueOf(rawValue).trim());
        } catch (NumberFormatException ex) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_ALERT_POLICY, label + "必须为整数");
        }
    }
}

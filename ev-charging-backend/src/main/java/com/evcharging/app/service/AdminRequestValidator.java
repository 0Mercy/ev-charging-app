package com.evcharging.app.service;

import com.evcharging.app.config.AdminBadRequestException;
import com.evcharging.app.config.AdminErrorCode;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;

public final class AdminRequestValidator {

    private static final Set<String> ALERT_TYPES = Set.of(
            "OFFLINE",
            "FAULT",
            "OVER_VOLTAGE",
            "UNDER_VOLTAGE",
            "OVERCURRENT",
            "CHARGE_INTERRUPTED",
            "DISCONNECT"
    );

    private static final Set<String> ALERT_STAGES = Set.of(
            "FOLLOWED_UP",
            "ASSIGNED",
            "ESCALATED",
            "OVERDUE",
            "CRITICAL",
            "AUTO_ESCALATED",
            "REPEATED"
    );

    private AdminRequestValidator() {
    }

    public static void validateAlertType(String alertType) {
        if (alertType == null || alertType.isBlank()) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_ALERT_TYPE, "告警类型不能为空");
        }
        if (!ALERT_TYPES.contains(alertType.trim().toUpperCase())) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_ALERT_TYPE, "告警类型不合法");
        }
    }

    public static void validateAlertStage(String stage) {
        if (stage == null || stage.isBlank()) {
            return;
        }
        if (!ALERT_STAGES.contains(stage.trim().toUpperCase())) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_ALERT_STAGE, "告警阶段筛选条件不合法");
        }
    }

    public static void validateAlertEscalationPolicy(Integer overdueHours, Integer followUpEscalationThreshold) {
        if (overdueHours == null || overdueHours < 1 || overdueHours > 72) {
            throw new AdminBadRequestException(
                    AdminErrorCode.ADMIN_INVALID_ALERT_POLICY,
                    "告警超时阈值必须在 1 到 72 小时之间"
            );
        }
        if (followUpEscalationThreshold == null || followUpEscalationThreshold < 1 || followUpEscalationThreshold > 9) {
            throw new AdminBadRequestException(
                    AdminErrorCode.ADMIN_INVALID_ALERT_POLICY,
                    "告警升级催办阈值必须在 1 到 9 次之间"
            );
        }
    }

    public static List<Long> parseIdList(Object idsObject, String emptyMessage) {
        if (!(idsObject instanceof List<?> rawIds) || rawIds.isEmpty()) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_ALERT_IDS, emptyMessage);
        }
        try {
            List<Long> ids = rawIds.stream()
                    .map(id -> Long.valueOf(String.valueOf(id)))
                    .filter(id -> id > 0)
                    .distinct()
                    .toList();
            if (ids.isEmpty()) {
                throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_ALERT_IDS, emptyMessage);
            }
            return ids;
        } catch (NumberFormatException ex) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_ALERT_IDS, "批量操作的告警编号格式不正确");
        }
    }

    public static void validatePositiveId(Long id, String label) {
        if (id == null || id <= 0) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_ALERT_ID, label + "不合法");
        }
    }

    public static void validateDate(String date, String label) {
        if (date == null || date.isBlank()) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_DATE, label + "不能为空");
        }
        try {
            LocalDate.parse(date);
        } catch (DateTimeParseException ex) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_DATE, label + "格式必须为 yyyy-MM-dd");
        }
    }

    public static void validateMonth(String month, String label) {
        if (month == null || month.isBlank()) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_MONTH, label + "不能为空");
        }
        try {
            YearMonth.parse(month);
        } catch (DateTimeParseException ex) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_MONTH, label + "格式必须为 yyyy-MM");
        }
    }

    public static void validateDateRange(String startDate, String endDate, String rangeLabel) {
        validateDate(startDate, rangeLabel + "开始日期");
        validateDate(endDate, rangeLabel + "结束日期");
        if (LocalDate.parse(startDate).isAfter(LocalDate.parse(endDate))) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_DATE_RANGE, rangeLabel + "开始日期不能晚于结束日期");
        }
    }
}

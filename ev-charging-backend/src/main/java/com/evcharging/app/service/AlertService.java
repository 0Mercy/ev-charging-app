package com.evcharging.app.service;

import com.evcharging.app.domain.entity.AlertRecord;
import com.evcharging.app.repository.AlertRecordRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AlertService {

    @Autowired
    private AlertRecordRepository alertRecordRepository;

    @Autowired
    private AlertEscalationPolicyService alertEscalationPolicyService;

    public AlertRecord createAlert(String pileId, String alertType, String message) {
        AlertRecord existing = alertRecordRepository
                .findFirstByPileIdAndAlertTypeAndResolvedOrderByCreateTimeDesc(pileId, alertType, false)
                .orElse(null);
        if (existing != null) {
            int currentCount = existing.getOccurrenceCount() == null ? 1 : existing.getOccurrenceCount();
            existing.setOccurrenceCount(currentCount + 1);
            existing.setLastOccurrenceTime(LocalDateTime.now());
            existing.setMessage(message);
            return alertRecordRepository.save(existing);
        }

        AlertRecord record = new AlertRecord();
        record.setPileId(pileId);
        record.setAlertType(alertType);
        record.setMessage(message);
        record.setResolved(false);
        record.setCreateTime(LocalDateTime.now());
        record.setLastOccurrenceTime(record.getCreateTime());
        record.setOccurrenceCount(1);
        return alertRecordRepository.save(record);
    }

    public List<AlertRecord> getUnresolvedAlerts() {
        return alertRecordRepository.findByResolvedOrderByCreateTimeDesc(false);
    }

    public List<AlertRecord> getAlerts(Boolean resolved) {
        return getAlerts(resolved, null, null, null, null, null);
    }

    public List<AlertRecord> getAlerts(Boolean resolved, String alertType, String pileId) {
        return getAlerts(resolved, alertType, pileId, null, null, null);
    }

    public List<AlertRecord> getAlerts(Boolean resolved, String alertType, String pileId, String stage) {
        return getAlerts(resolved, alertType, pileId, stage, null, null);
    }

    public List<AlertRecord> getAlerts(Boolean resolved, String alertType, String pileId, String stage, String assignedTo, Boolean unassigned) {
        List<AlertRecord> records = resolved == null
                ? alertRecordRepository.findAllByOrderByCreateTimeDesc()
                : alertRecordRepository.findByResolvedOrderByCreateTimeDesc(resolved);

        return records.stream()
                .filter(alert -> alertType == null || alertType.isBlank()
                        || alertType.equalsIgnoreCase(alert.getAlertType()))
                .filter(alert -> pileId == null || pileId.isBlank()
                        || pileId.equalsIgnoreCase(alert.getPileId()))
                .filter(alert -> assignedTo == null || assignedTo.isBlank()
                        || assignedTo.equalsIgnoreCase(alert.getAssignedTo()))
                .filter(alert -> unassigned == null || !unassigned
                        || alert.getAssignedTo() == null || alert.getAssignedTo().isBlank())
                .filter(alert -> matchesStageFilter(alert, stage))
                .collect(Collectors.toList());
    }

    public List<AlertRecord> getAlertsByPile(String pileId) {
        return alertRecordRepository.findByPileId(pileId);
    }

    public List<AlertRecord> getAlertsByIds(List<Long> alertIds) {
        if (alertIds == null || alertIds.isEmpty()) {
            return List.of();
        }
        return alertRecordRepository.findAllById(alertIds).stream()
                .sorted(Comparator.comparing(AlertRecord::getCreateTime, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    public Map<String, Object> getAlertSummary() {
        List<AlertRecord> all = alertRecordRepository.findAllByOrderByCreateTimeDesc();
        List<AlertRecord> unresolvedRecords = all.stream()
                .filter(alert -> !Boolean.TRUE.equals(alert.getResolved()))
                .collect(Collectors.toList());
        List<AlertRecord> resolvedRecords = all.stream()
                .filter(alert -> Boolean.TRUE.equals(alert.getResolved()))
                .collect(Collectors.toList());

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", all.size());
        summary.put("unresolved", unresolvedRecords.size());
        summary.put("resolved", resolvedRecords.size());
        summary.put("offline", all.stream().filter(alert -> "OFFLINE".equalsIgnoreCase(alert.getAlertType())).count());
        summary.put("fault", all.stream().filter(alert ->
                "FAULT".equalsIgnoreCase(alert.getAlertType())
                        || "OVER_VOLTAGE".equalsIgnoreCase(alert.getAlertType())
                        || "UNDER_VOLTAGE".equalsIgnoreCase(alert.getAlertType())
                        || "OVERCURRENT".equalsIgnoreCase(alert.getAlertType())
        ).count());
        summary.put("interrupted", all.stream().filter(alert ->
                "CHARGE_INTERRUPTED".equalsIgnoreCase(alert.getAlertType())
                        || "DISCONNECT".equalsIgnoreCase(alert.getAlertType())
        ).count());
        summary.put("overdueUnresolved", unresolvedRecords.stream().filter(this::isAlertOverdue).count());
        summary.put("criticalUnresolved", unresolvedRecords.stream()
                .filter(alert -> alertSeverityScore(alert.getAlertType()) >= 3)
                .count());
        summary.put("followedUpUnresolved", unresolvedRecords.stream()
                .filter(alert -> (alert.getFollowUpCount() == null ? 0 : alert.getFollowUpCount()) > 0)
                .count());
        summary.put("assignedUnresolved", unresolvedRecords.stream()
                .filter(alert -> alert.getAssignedTo() != null && !alert.getAssignedTo().isBlank())
                .count());
        summary.put("escalatedUnresolved", unresolvedRecords.stream()
                .filter(this::isAlertEscalated)
                .count());
        summary.put("repeatedUnresolved", unresolvedRecords.stream()
                .filter(alert -> (alert.getOccurrenceCount() == null ? 1 : alert.getOccurrenceCount()) > 1)
                .count());
        summary.put("resolvedToday", resolvedRecords.stream()
                .filter(alert -> alert.getResolveTime() != null && LocalDate.now().equals(alert.getResolveTime().toLocalDate()))
                .count());
        summary.put("avgResolveMinutes", resolvedRecords.stream()
                .filter(alert -> alert.getCreateTime() != null
                        && alert.getResolveTime() != null
                        && !alert.getResolveTime().isBefore(alert.getCreateTime()))
                .mapToLong(alert -> Duration.between(alert.getCreateTime(), alert.getResolveTime()).toMinutes())
                .average()
                .orElse(0));
        summary.put("typeDistribution", buildTypeDistribution(all));
        summary.put("topPiles", buildTopPiles(all));
        summary.put("recentTrend", buildRecentTrend(all, 7));
        return summary;
    }

    public AlertRecord resolveAlert(Long alertId, String resolvedBy, String resolveNote) {
        AlertRecord alert = alertRecordRepository.findById(alertId)
                .orElseThrow(() -> new RuntimeException("告警不存在"));
        applyResolution(alert, resolvedBy, resolveNote);
        return alertRecordRepository.save(alert);
    }

    public Map<String, Object> resolveAlerts(List<Long> alertIds, String resolvedBy, String resolveNote) {
        if (alertIds == null || alertIds.isEmpty()) {
            throw new RuntimeException("请选择需要处理的告警");
        }

        Set<Long> requestedIds = new HashSet<>(alertIds);
        List<AlertRecord> records = alertRecordRepository.findAllById(requestedIds);
        if (records.isEmpty()) {
            throw new RuntimeException("未找到可处理的告警");
        }

        Set<Long> foundIds = records.stream().map(AlertRecord::getId).collect(Collectors.toSet());
        List<Long> missingIds = requestedIds.stream()
                .filter(id -> !foundIds.contains(id))
                .sorted()
                .collect(Collectors.toList());

        List<AlertRecord> updatedRecords = new ArrayList<>();
        List<Long> skippedResolvedIds = new ArrayList<>();
        for (AlertRecord alert : records) {
            if (Boolean.TRUE.equals(alert.getResolved())) {
                skippedResolvedIds.add(alert.getId());
                continue;
            }
            applyResolution(alert, resolvedBy, resolveNote);
            updatedRecords.add(alert);
        }

        if (updatedRecords.isEmpty()) {
            throw new RuntimeException("所选告警均已处理，无需重复提交");
        }

        alertRecordRepository.saveAll(updatedRecords);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("resolvedCount", updatedRecords.size());
        result.put("resolvedIds", updatedRecords.stream().map(AlertRecord::getId).sorted().collect(Collectors.toList()));
        result.put("skippedResolvedCount", skippedResolvedIds.size());
        result.put("skippedResolvedIds", skippedResolvedIds.stream().sorted().collect(Collectors.toList()));
        result.put("missingCount", missingIds.size());
        result.put("missingIds", missingIds);
        return result;
    }

    public AlertRecord followUpAlert(Long alertId, String followedUpBy, String followUpNote) {
        AlertRecord alert = alertRecordRepository.findById(alertId)
                .orElseThrow(() -> new RuntimeException("告警不存在"));
        applyFollowUp(alert, followedUpBy, followUpNote);
        return alertRecordRepository.save(alert);
    }

    public AlertRecord assignAlert(Long alertId, String assignedTo, String assignNote) {
        AlertRecord alert = alertRecordRepository.findById(alertId)
                .orElseThrow(() -> new RuntimeException("告警不存在"));
        applyAssignment(alert, assignedTo, assignNote);
        return alertRecordRepository.save(alert);
    }

    public Map<String, Object> followUpAlerts(List<Long> alertIds, String followedUpBy, String followUpNote) {
        if (alertIds == null || alertIds.isEmpty()) {
            throw new RuntimeException("请选择需要催办的告警");
        }

        Set<Long> requestedIds = new HashSet<>(alertIds);
        List<AlertRecord> records = alertRecordRepository.findAllById(requestedIds);
        if (records.isEmpty()) {
            throw new RuntimeException("未找到可催办的告警");
        }

        Set<Long> foundIds = records.stream().map(AlertRecord::getId).collect(Collectors.toSet());
        List<Long> missingIds = requestedIds.stream()
                .filter(id -> !foundIds.contains(id))
                .sorted()
                .collect(Collectors.toList());

        List<AlertRecord> updatedRecords = new ArrayList<>();
        List<Long> skippedResolvedIds = new ArrayList<>();
        for (AlertRecord alert : records) {
            if (Boolean.TRUE.equals(alert.getResolved())) {
                skippedResolvedIds.add(alert.getId());
                continue;
            }
            applyFollowUp(alert, followedUpBy, followUpNote);
            updatedRecords.add(alert);
        }

        if (updatedRecords.isEmpty()) {
            throw new RuntimeException("所选告警均已处理，无需催办");
        }

        alertRecordRepository.saveAll(updatedRecords);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("followedUpCount", updatedRecords.size());
        result.put("followedUpIds", updatedRecords.stream().map(AlertRecord::getId).sorted().collect(Collectors.toList()));
        result.put("skippedResolvedCount", skippedResolvedIds.size());
        result.put("skippedResolvedIds", skippedResolvedIds.stream().sorted().collect(Collectors.toList()));
        result.put("missingCount", missingIds.size());
        result.put("missingIds", missingIds);
        result.put("maxFollowUpCount", updatedRecords.stream()
                .mapToInt(alert -> alert.getFollowUpCount() == null ? 0 : alert.getFollowUpCount())
                .max()
                .orElse(0));
        return result;
    }

    public Map<String, Object> assignAlerts(List<Long> alertIds, String assignedTo, String assignNote) {
        if (alertIds == null || alertIds.isEmpty()) {
            throw new RuntimeException("请选择需要指派的告警");
        }

        Set<Long> requestedIds = new HashSet<>(alertIds);
        List<AlertRecord> records = alertRecordRepository.findAllById(requestedIds);
        if (records.isEmpty()) {
            throw new RuntimeException("未找到可指派的告警");
        }

        Set<Long> foundIds = records.stream().map(AlertRecord::getId).collect(Collectors.toSet());
        List<Long> missingIds = requestedIds.stream()
                .filter(id -> !foundIds.contains(id))
                .sorted()
                .collect(Collectors.toList());

        List<AlertRecord> updatedRecords = new ArrayList<>();
        List<Long> skippedResolvedIds = new ArrayList<>();
        for (AlertRecord alert : records) {
            if (Boolean.TRUE.equals(alert.getResolved())) {
                skippedResolvedIds.add(alert.getId());
                continue;
            }
            applyAssignment(alert, assignedTo, assignNote);
            updatedRecords.add(alert);
        }

        if (updatedRecords.isEmpty()) {
            throw new RuntimeException("所选告警均已处理，无需重复指派");
        }

        alertRecordRepository.saveAll(updatedRecords);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("assignedCount", updatedRecords.size());
        result.put("assignedIds", updatedRecords.stream().map(AlertRecord::getId).sorted().collect(Collectors.toList()));
        result.put("skippedResolvedCount", skippedResolvedIds.size());
        result.put("skippedResolvedIds", skippedResolvedIds.stream().sorted().collect(Collectors.toList()));
        result.put("missingCount", missingIds.size());
        result.put("missingIds", missingIds);
        result.put("assignedTo", assignedTo);
        return result;
    }

    public Map<String, Object> autoEscalateOverdueAlerts(String operator, String escalationNote) {
        return autoEscalateOverdueAlerts(operator, escalationNote, false);
    }

    public Map<String, Object> autoEscalateOverdueAlerts(String operator, String escalationNote, boolean forceExecute) {
        if (!forceExecute && !alertEscalationPolicyService.isAutoEscalationEnabled()) {
            return Map.of(
                    "escalatedCount", 0,
                    "escalatedIds", List.of(),
                    "maxFollowUpCount", 0,
                    "autoEscalationEnabled", false
            );
        }

        List<AlertRecord> overdueAlerts = alertRecordRepository.findByResolvedOrderByCreateTimeDesc(false).stream()
                .filter(this::isAlertOverdue)
                .filter(alert -> !isAlertEscalated(alert))
                .collect(Collectors.toList());

        if (overdueAlerts.isEmpty()) {
            return Map.of(
                    "escalatedCount", 0,
                    "escalatedIds", List.of(),
                    "maxFollowUpCount", 0,
                    "autoEscalationEnabled", alertEscalationPolicyService.isAutoEscalationEnabled()
            );
        }

        overdueAlerts.forEach(alert -> applyEscalation(alert, operator, escalationNote));
        alertRecordRepository.saveAll(overdueAlerts);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("escalatedCount", overdueAlerts.size());
        result.put("escalatedIds", overdueAlerts.stream().map(AlertRecord::getId).sorted().collect(Collectors.toList()));
        result.put("maxFollowUpCount", overdueAlerts.stream()
                .mapToInt(alert -> alert.getFollowUpCount() == null ? 0 : alert.getFollowUpCount())
                .max()
                .orElse(0));
        result.put("autoEscalationEnabled", alertEscalationPolicyService.isAutoEscalationEnabled());
        return result;
    }

    private void applyResolution(AlertRecord alert, String resolvedBy, String resolveNote) {
        if (Boolean.TRUE.equals(alert.getResolved())) {
            throw new RuntimeException("该告警已处理，无需重复提交");
        }
        alert.setResolved(true);
        alert.setResolvedBy(resolvedBy);
        alert.setResolveNote(resolveNote);
        alert.setResolveTime(LocalDateTime.now());
    }

    private void applyFollowUp(AlertRecord alert, String followedUpBy, String followUpNote) {
        if (Boolean.TRUE.equals(alert.getResolved())) {
            throw new RuntimeException("该告警已处理，无需催办");
        }
        int currentCount = alert.getFollowUpCount() == null ? 0 : alert.getFollowUpCount();
        alert.setFollowUpCount(currentCount + 1);
        alert.setLastFollowUpBy(followedUpBy);
        alert.setLastFollowUpNote(followUpNote);
        alert.setLastFollowUpTime(LocalDateTime.now());
    }

    private void applyAssignment(AlertRecord alert, String assignedTo, String assignNote) {
        if (Boolean.TRUE.equals(alert.getResolved())) {
            throw new RuntimeException("该告警已处理，无需指派");
        }
        alert.setAssignedTo(assignedTo);
        alert.setAssignNote(assignNote);
        alert.setAssignedTime(LocalDateTime.now());
    }

    private void applyEscalation(AlertRecord alert, String operator, String escalationNote) {
        if (Boolean.TRUE.equals(alert.getResolved())) {
            return;
        }
        int currentCount = alert.getFollowUpCount() == null ? 0 : alert.getFollowUpCount();
        alert.setFollowUpCount(Math.max(alertEscalationPolicyService.getFollowUpEscalationThreshold(), currentCount + 1));
        alert.setLastFollowUpBy(operator);
        alert.setLastFollowUpNote(escalationNote);
        alert.setLastFollowUpTime(LocalDateTime.now());
    }

    private boolean isAlertOverdue(AlertRecord alert) {
        return alert.getCreateTime() != null
                && Duration.between(alert.getCreateTime(), LocalDateTime.now()).toMinutes()
                >= (long) alertEscalationPolicyService.getOverdueHours() * 60;
    }

    private boolean isAlertEscalated(AlertRecord alert) {
        return (alert.getFollowUpCount() == null ? 0 : alert.getFollowUpCount())
                >= alertEscalationPolicyService.getFollowUpEscalationThreshold();
    }

    private boolean matchesStageFilter(AlertRecord alert, String stage) {
        if (stage == null || stage.isBlank()) {
            return true;
        }
        if (Boolean.TRUE.equals(alert.getResolved())) {
            return false;
        }
        return switch (stage.toUpperCase()) {
            case "FOLLOWED_UP" -> (alert.getFollowUpCount() == null ? 0 : alert.getFollowUpCount()) > 0;
            case "ASSIGNED" -> alert.getAssignedTo() != null && !alert.getAssignedTo().isBlank();
            case "ESCALATED" -> isAlertEscalated(alert);
            case "OVERDUE" -> isAlertOverdue(alert);
            case "CRITICAL" -> alertSeverityScore(alert.getAlertType()) >= 3;
            case "AUTO_ESCALATED" -> "SYSTEM_AUTO_ESCALATE".equalsIgnoreCase(alert.getLastFollowUpBy());
            case "REPEATED" -> (alert.getOccurrenceCount() == null ? 1 : alert.getOccurrenceCount()) > 1;
            default -> true;
        };
    }

    private int alertSeverityScore(String alertType) {
        if (alertType == null) {
            return 1;
        }
        return switch (alertType.toUpperCase()) {
            case "FAULT", "OVER_VOLTAGE", "UNDER_VOLTAGE", "OVERCURRENT" -> 3;
            case "CHARGE_INTERRUPTED", "DISCONNECT" -> 2;
            default -> 1;
        };
    }

    private List<Map<String, Object>> buildTypeDistribution(List<AlertRecord> records) {
        return records.stream()
                .collect(Collectors.groupingBy(
                        alert -> alert.getAlertType() == null || alert.getAlertType().isBlank() ? "UNKNOWN" : alert.getAlertType().toUpperCase(),
                        LinkedHashMap::new,
                        Collectors.toList()
                ))
                .entrySet()
                .stream()
                .sorted(Comparator.comparingInt((Map.Entry<String, List<AlertRecord>> entry) -> entry.getValue().size()).reversed())
                .map(entry -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("type", entry.getKey());
                    item.put("count", entry.getValue().size());
                    item.put("unresolvedCount", entry.getValue().stream().filter(alert -> !Boolean.TRUE.equals(alert.getResolved())).count());
                    return item;
                })
                .collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildTopPiles(List<AlertRecord> records) {
        return records.stream()
                .collect(Collectors.groupingBy(
                        alert -> alert.getPileId() == null || alert.getPileId().isBlank() ? "UNKNOWN" : alert.getPileId(),
                        LinkedHashMap::new,
                        Collectors.toList()
                ))
                .entrySet()
                .stream()
                .map(entry -> {
                    List<AlertRecord> pileAlerts = entry.getValue();
                    long unresolvedCount = pileAlerts.stream().filter(alert -> !Boolean.TRUE.equals(alert.getResolved())).count();
                    long criticalCount = pileAlerts.stream()
                            .filter(alert -> !Boolean.TRUE.equals(alert.getResolved()) && alertSeverityScore(alert.getAlertType()) >= 3)
                            .count();
                    LocalDateTime latestTime = pileAlerts.stream()
                            .map(AlertRecord::getCreateTime)
                            .filter(time -> time != null)
                            .max(LocalDateTime::compareTo)
                            .orElse(null);

                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("pileId", entry.getKey());
                    item.put("count", pileAlerts.size());
                    item.put("unresolvedCount", unresolvedCount);
                    item.put("criticalCount", criticalCount);
                    item.put("latestCreateTime", latestTime);
                    return item;
                })
                .sorted(
                        Comparator.<Map<String, Object>>comparingLong(item -> ((Number) item.get("unresolvedCount")).longValue()).reversed()
                                .thenComparing(Comparator.comparingLong((Map<String, Object> item) -> ((Number) item.get("count")).longValue()).reversed())
                                .thenComparing(item -> (LocalDateTime) item.get("latestCreateTime"), Comparator.nullsLast(Comparator.reverseOrder()))
                )
                .limit(5)
                .collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildRecentTrend(List<AlertRecord> records, int days) {
        LocalDate today = LocalDate.now();
        List<Map<String, Object>> trend = new ArrayList<>();
        for (int offset = days - 1; offset >= 0; offset--) {
            LocalDate date = today.minusDays(offset);
            List<AlertRecord> dailyAlerts = records.stream()
                    .filter(alert -> alert.getCreateTime() != null && date.equals(alert.getCreateTime().toLocalDate()))
                    .collect(Collectors.toList());

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", date.toString());
            item.put("total", dailyAlerts.size());
            item.put("critical", dailyAlerts.stream().filter(alert -> alertSeverityScore(alert.getAlertType()) >= 3).count());
            item.put("unresolved", dailyAlerts.stream().filter(alert -> !Boolean.TRUE.equals(alert.getResolved())).count());
            trend.add(item);
        }
        return trend;
    }
}

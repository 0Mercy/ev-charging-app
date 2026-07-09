package com.evcharging.app.service;

import com.evcharging.app.domain.entity.ChargingOrder;
import com.evcharging.app.domain.entity.AdminNotification;
import com.evcharging.app.domain.entity.AdminUser;
import com.evcharging.app.domain.entity.AlertRecord;
import com.evcharging.app.domain.entity.User;
import com.evcharging.app.repository.AdminNotificationRepository;
import com.evcharging.app.repository.AdminUserRepository;
import com.evcharging.app.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.format.DateTimeFormatter;

/**
 * 统一消息推送服务
 * 支持充电完成、异常告警、预约提醒等场景
 * 
 * 当前实现: 控制台日志模拟推送
 * 生产环境可替换为: 微信模板消息、短信、邮件等
 */
@Service
public class NotificationService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private AdminNotificationRepository adminNotificationRepository;

    @Autowired
    private AlertEscalationPolicyService alertEscalationPolicyService;

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /**
     * 充电完成通知 - 推送费用账单
     */
    public void notifyChargingComplete(ChargingOrder order) {
        User user = userRepository.findById(order.getUserId()).orElse(null);
        if (user == null) {
            System.err.println("[通知] 用户不存在: " + order.getUserId());
            return;
        }

        String message = String.format(
            "【充电完成】\n" +
            "订单号: %s\n" +
            "充电桩: %s\n" +
            "充电时长: %s\n" +
            "充电量: %.2f kWh\n" +
            "电费: ¥%.2f\n" +
            "服务费: ¥%.2f\n" +
            "总费用: ¥%.2f\n" +
            "碳减排: %.2f kg CO₂\n" +
            "当前余额: ¥%.2f",
            order.getOrderId(),
            order.getPileId(),
            formatDuration(order),
            order.getTotalElectricity(),
            order.getElectricityFee(),
            order.getServiceFee(),
            order.getTotalFee(),
            order.getCarbonEmission(),
            user.getBalance()
        );

        pushMessage(user.getId(), user.getPhone(), "充电完成", message);
    }

    /**
     * 充电异常通知 - 故障/过压/断线
     */
    public void notifyChargingAlert(Long userId, String pileId, String alertType, String alertMessage) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            System.err.println("[通知] 用户不存在: " + userId);
            return;
        }

        String message = String.format(
            "【充电异常】\n" +
            "充电桩: %s\n" +
            "异常类型: %s\n" +
            "详情: %s\n" +
            "请及时处理或联系客服",
            pileId,
            translateAlertType(alertType),
            alertMessage
        );

        pushMessage(userId, user.getPhone(), "充电异常", message);
    }

    /**
     * 预约提醒通知 - 预约即将开始
     */
    public void notifyReservationReminder(Long userId, String pileId, String reserveTime) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            System.err.println("[通知] 用户不存在: " + userId);
            return;
        }

        String message = String.format(
            "【预约提醒】\n" +
            "您预约的充电桩 %s\n" +
            "预约时间: %s\n" +
            "请准时前往充电",
            pileId,
            reserveTime
        );

        pushMessage(userId, user.getPhone(), "预约提醒", message);
    }

    /**
     * 预约过期通知
     */
    public void notifyReservationExpired(Long userId, String pileId, String reserveTime) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return;
        }

        String message = String.format(
            "【预约已过期】\n" +
            "充电桩: %s\n" +
            "预约时间: %s\n" +
            "您未在预约时间内使用，预约已自动取消",
            pileId,
            reserveTime
        );

        pushMessage(userId, user.getPhone(), "预约过期", message);
    }

    /**
     * 余额不足通知
     */
    public void notifyLowBalance(Long userId, BigDecimal currentBalance, BigDecimal requiredAmount) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return;
        }

        String message = String.format(
            "【余额不足】\n" +
            "当前余额: ¥%.2f\n" +
            "需要支付: ¥%.2f\n" +
            "请及时充值",
            currentBalance,
            requiredAmount
        );

        pushMessage(userId, user.getPhone(), "余额不足", message);
    }

    /**
     * 告警催办/升级通知 - 推送给值班管理员
     */
    public Map<String, Object> notifyAdminAlertFollowUp(AlertRecord alert, String operator, String followUpNote) {
        List<AdminUser> recipients = getAlertRecipients();
        boolean escalated = isAlertEscalated(alert);
        String title = escalated ? "告警升级通知" : "告警催办通知";
        String content = String.format(
                "【%s】\n" +
                        "充电桩: %s\n" +
                        "异常类型: %s\n" +
                        "告警内容: %s\n" +
                        "创建时间: %s\n" +
                        "当前持续时长: %s\n" +
                        "催办次数: %d\n" +
                        "发起人: %s\n" +
                        "说明: %s",
                title,
                alert.getPileId(),
                translateAlertType(alert.getAlertType()),
                safeText(alert.getMessage()),
                alert.getCreateTime() == null ? "--" : DATE_FORMATTER.format(alert.getCreateTime()),
                formatAlertDuration(alert.getCreateTime()),
                alert.getFollowUpCount() == null ? 0 : alert.getFollowUpCount(),
                operator == null || operator.isBlank() ? "系统" : operator,
                safeText(followUpNote)
        );
        pushAdminMessage(
                recipients,
                escalated ? "ALERT_ESCALATION" : "ALERT_FOLLOW_UP",
                title,
                content,
                "ALERT",
                alert.getId() == null ? null : String.valueOf(alert.getId()),
                escalated ? "HIGH" : "MEDIUM",
                operator
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("recipientCount", recipients.size());
        result.put("recipientUsernames", recipients.stream().map(AdminUser::getUsername).toList());
        result.put("escalated", escalated);
        return result;
    }

    public Map<String, Object> notifyAdminAlertBatchFollowUp(List<AlertRecord> alerts, String operator, String followUpNote) {
        List<AdminUser> recipients = getAlertRecipients();
        long escalatedCount = alerts.stream()
                .filter(this::isAlertEscalated)
                .count();
        String title = escalatedCount > 0 ? "批量告警升级通知" : "批量告警催办通知";
        String pileSummary = alerts.stream()
                .limit(5)
                .map(AlertRecord::getPileId)
                .distinct()
                .reduce((left, right) -> left + "、" + right)
                .orElse("--");
        String content = String.format(
                "【%s】\n" +
                        "告警数量: %d\n" +
                        "涉及充电桩: %s%s\n" +
                        "升级告警数量: %d\n" +
                        "发起人: %s\n" +
                        "说明: %s",
                title,
                alerts.size(),
                pileSummary,
                alerts.size() > 5 ? " 等" : "",
                escalatedCount,
                operator == null || operator.isBlank() ? "系统" : operator,
                safeText(followUpNote)
        );
        pushAdminMessage(
                recipients,
                escalatedCount > 0 ? "ALERT_ESCALATION" : "ALERT_FOLLOW_UP",
                title,
                content,
                "ALERT_BATCH",
                alerts.stream().map(AlertRecord::getId).findFirst().map(String::valueOf).orElse(null),
                escalatedCount > 0 ? "HIGH" : "MEDIUM",
                operator
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("recipientCount", recipients.size());
        result.put("recipientUsernames", recipients.stream().map(AdminUser::getUsername).toList());
        result.put("escalatedCount", escalatedCount);
        return result;
    }

    public List<AdminUser> getActiveAlertHandlers() {
        return getAlertRecipients();
    }

    public Map<String, Object> notifyAdminAlertAssignment(AlertRecord alert, String operator, String assignedTo, String assignNote) {
        List<AdminUser> recipients = getAlertRecipients().stream()
                .filter(admin -> admin.getUsername().equalsIgnoreCase(assignedTo))
                .toList();
        String title = "告警责任人指派通知";
        String content = String.format(
                "【%s】\n" +
                        "充电桩: %s\n" +
                        "异常类型: %s\n" +
                        "告警内容: %s\n" +
                        "创建时间: %s\n" +
                        "当前持续时长: %s\n" +
                        "指派给: %s\n" +
                        "发起人: %s\n" +
                        "说明: %s",
                title,
                alert.getPileId(),
                translateAlertType(alert.getAlertType()),
                safeText(alert.getMessage()),
                alert.getCreateTime() == null ? "--" : DATE_FORMATTER.format(alert.getCreateTime()),
                formatAlertDuration(alert.getCreateTime()),
                assignedTo,
                operator == null || operator.isBlank() ? "系统" : operator,
                safeText(assignNote)
        );
        pushAdminMessage(
                recipients,
                "ALERT_ASSIGNMENT",
                title,
                content,
                "ALERT",
                alert.getId() == null ? null : String.valueOf(alert.getId()),
                "MEDIUM",
                operator
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("recipientCount", recipients.size());
        result.put("recipientUsernames", recipients.stream().map(AdminUser::getUsername).toList());
        result.put("assignedTo", assignedTo);
        return result;
    }

    public Map<String, Object> notifyAdminAlertBatchAssignment(List<AlertRecord> alerts, String operator, String assignedTo, String assignNote) {
        List<AdminUser> recipients = getAlertRecipients().stream()
                .filter(admin -> admin.getUsername().equalsIgnoreCase(assignedTo))
                .toList();
        String title = "批量告警责任人指派通知";
        String pileSummary = alerts.stream()
                .limit(5)
                .map(AlertRecord::getPileId)
                .distinct()
                .reduce((left, right) -> left + "、" + right)
                .orElse("--");
        String content = String.format(
                "【%s】\n" +
                        "告警数量: %d\n" +
                        "涉及充电桩: %s%s\n" +
                        "指派给: %s\n" +
                        "发起人: %s\n" +
                        "说明: %s",
                title,
                alerts.size(),
                pileSummary,
                alerts.size() > 5 ? " 等" : "",
                assignedTo,
                operator == null || operator.isBlank() ? "系统" : operator,
                safeText(assignNote)
        );
        pushAdminMessage(
                recipients,
                "ALERT_ASSIGNMENT",
                title,
                content,
                "ALERT_BATCH",
                alerts.stream().map(AlertRecord::getId).findFirst().map(String::valueOf).orElse(null),
                "MEDIUM",
                operator
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("recipientCount", recipients.size());
        result.put("recipientUsernames", recipients.stream().map(AdminUser::getUsername).toList());
        result.put("assignedTo", assignedTo);
        return result;
    }

    public Map<String, Object> getAdminNotificationSummary(Long adminUserId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", adminNotificationRepository.countByAdminUserId(adminUserId));
        result.put("unread", adminNotificationRepository.countByAdminUserIdAndReadStatus(adminUserId, false));
        result.put("read", adminNotificationRepository.countByAdminUserIdAndReadStatus(adminUserId, true));
        result.put("highPriorityUnread", adminNotificationRepository.countByAdminUserIdAndPriorityLevelAndReadStatus(adminUserId, "HIGH", false));
        return result;
    }

    public Map<String, Object> getAdminNotifications(Long adminUserId, String category, Boolean readStatus, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.max(size, 1));
        Page<AdminNotification> notificationPage;
        String normalizedCategory = category == null || category.isBlank() ? null : category.trim().toUpperCase();
        if (normalizedCategory != null && readStatus != null) {
            notificationPage = adminNotificationRepository.findByAdminUserIdAndCategoryAndReadStatusOrderByCreateTimeDesc(
                    adminUserId,
                    normalizedCategory,
                    readStatus,
                    pageable
            );
        } else if (normalizedCategory != null) {
            notificationPage = adminNotificationRepository.findByAdminUserIdAndCategoryOrderByCreateTimeDesc(
                    adminUserId,
                    normalizedCategory,
                    pageable
            );
        } else if (readStatus != null) {
            notificationPage = adminNotificationRepository.findByAdminUserIdAndReadStatusOrderByCreateTimeDesc(
                    adminUserId,
                    readStatus,
                    pageable
            );
        } else {
            notificationPage = adminNotificationRepository.findByAdminUserIdOrderByCreateTimeDesc(adminUserId, pageable);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("notifications", notificationPage.getContent());
        result.put("page", notificationPage.getNumber());
        result.put("size", notificationPage.getSize());
        result.put("total", notificationPage.getTotalElements());
        result.put("unread", adminNotificationRepository.countByAdminUserIdAndReadStatus(adminUserId, false));
        return result;
    }

    public AdminNotification markAdminNotificationRead(Long notificationId, Long adminUserId) {
        AdminNotification notification = adminNotificationRepository.findById(notificationId)
                .orElseThrow(() -> new IllegalArgumentException("通知不存在"));
        if (!notification.getAdminUserId().equals(adminUserId)) {
            throw new IllegalArgumentException("不能操作其他管理员的通知");
        }
        if (!Boolean.TRUE.equals(notification.getReadStatus())) {
            notification.setReadStatus(true);
            notification.setReadTime(LocalDateTime.now());
            notification = adminNotificationRepository.save(notification);
        }
        return notification;
    }

    public Map<String, Object> markAllAdminNotificationsRead(Long adminUserId) {
        List<AdminNotification> unreadNotifications = new ArrayList<>(
                adminNotificationRepository.findAllByAdminUserIdAndReadStatusOrderByCreateTimeDesc(adminUserId, false)
        );
        unreadNotifications.forEach(notification -> {
            notification.setReadStatus(true);
            notification.setReadTime(LocalDateTime.now());
        });
        if (!unreadNotifications.isEmpty()) {
            adminNotificationRepository.saveAll(unreadNotifications);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("updatedCount", unreadNotifications.size());
        result.put("unread", adminNotificationRepository.countByAdminUserIdAndReadStatus(adminUserId, false));
        return result;
    }

    // ============ 私有方法 ============

    /**
     * 底层推送实现 - 当前为控制台日志模拟
     * 生产环境替换为:
     * - 微信模板消息: WxMaService.getMsgService().sendTemplateMsg()
     * - 短信: 阿里云SMS/腾讯云SMS
     * - 邮件: JavaMailSender
     */
    private void pushMessage(Long userId, String phone, String title, String content) {
        System.out.println("════════════════════════════════════════");
        System.out.println("[消息推送]");
        System.out.println("接收人: 用户ID=" + userId + ", 手机=" + maskPhone(phone));
        System.out.println("标题: " + title);
        System.out.println("内容:\n" + content);
        System.out.println("════════════════════════════════════════");
        
        // TODO: 接入真实推送渠道
        // 微信小程序模板消息示例:
        // WxMaTemplateMessage templateMessage = WxMaTemplateMessage.builder()
        //     .toUser(user.getOpenId())
        //     .templateId("充电完成通知模板ID")
        //     .data(...)
        //     .build();
        // wxMaService.getMsgService().sendTemplateMsg(templateMessage);
    }

    private String formatDuration(ChargingOrder order) {
        if (order.getStartTime() == null || order.getEndTime() == null) {
            return "未知";
        }
        long seconds = java.time.Duration.between(order.getStartTime(), order.getEndTime()).getSeconds();
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        if (hours > 0) {
            return String.format("%d小时%d分钟", hours, minutes);
        }
        return String.format("%d分钟", minutes);
    }

    private String translateAlertType(String alertType) {
        if (alertType == null || alertType.isBlank()) {
            return "未知告警";
        }
        return switch (alertType.toUpperCase()) {
            case "OVERVOLTAGE", "OVER_VOLTAGE" -> "过压告警";
            case "OVERCURRENT" -> "过流告警";
            case "OVERTEMP" -> "过温告警";
            case "UNDER_VOLTAGE" -> "欠压告警";
            case "FAULT" -> "设备故障";
            case "OFFLINE" -> "设备离线";
            case "DISCONNECT", "CHARGE_INTERRUPTED" -> "充电中断";
            default -> alertType;
        };
    }

    private List<AdminUser> getAlertRecipients() {
        return adminUserRepository.findByStatusOrderByRoleCodeAscUsernameAsc(0).stream()
                .filter(admin -> "SUPER_ADMIN".equals(admin.getRoleCode())
                        || "OPS".equals(admin.getRoleCode())
                        || "CSR".equals(admin.getRoleCode()))
                .toList();
    }

    private void pushAdminMessage(List<AdminUser> recipients,
                                  String category,
                                  String title,
                                  String content,
                                  String relatedType,
                                  String relatedId,
                                  String priorityLevel,
                                  String sender) {
        System.out.println("════════════════════════════════════════");
        System.out.println("[管理员通知]");
        System.out.println("接收人数量: " + recipients.size());
        System.out.println("接收人: " + recipients.stream()
                .map(admin -> admin.getUsername() + "(" + admin.getRoleCode() + ")")
                .reduce((left, right) -> left + ", " + right)
                .orElse("无"));
        System.out.println("标题: " + title);
        System.out.println("内容:\n" + content);
        System.out.println("════════════════════════════════════════");

        if (recipients.isEmpty()) {
            return;
        }
        List<AdminNotification> notifications = recipients.stream()
                .map(admin -> {
                    AdminNotification notification = new AdminNotification();
                    notification.setAdminUserId(admin.getId());
                    notification.setAdminUsername(admin.getUsername());
                    notification.setAdminDisplayName(admin.getDisplayName());
                    notification.setRoleCode(admin.getRoleCode());
                    notification.setCategory(category == null || category.isBlank() ? "GENERAL" : category.trim().toUpperCase());
                    notification.setTitle(title);
                    notification.setContent(content);
                    notification.setRelatedType(relatedType);
                    notification.setRelatedId(relatedId);
                    notification.setPriorityLevel(priorityLevel == null || priorityLevel.isBlank() ? "MEDIUM" : priorityLevel.trim().toUpperCase());
                    notification.setSender(sender == null || sender.isBlank() ? "系统" : sender);
                    notification.setReadStatus(false);
                    notification.setCreateTime(LocalDateTime.now());
                    return notification;
                })
                .toList();
        adminNotificationRepository.saveAll(notifications);
    }

    private boolean isAlertEscalated(AlertRecord alert) {
        return (alert.getFollowUpCount() == null ? 0 : alert.getFollowUpCount())
                >= alertEscalationPolicyService.getFollowUpEscalationThreshold();
    }

    private String formatAlertDuration(LocalDateTime createTime) {
        if (createTime == null) {
            return "--";
        }
        long minutes = Duration.between(createTime, LocalDateTime.now()).toMinutes();
        if (minutes < 1) {
            return "不到 1 分钟";
        }
        if (minutes < 60) {
            return minutes + " 分钟";
        }
        long hours = minutes / 60;
        long remainMinutes = minutes % 60;
        if (hours < 24) {
            return remainMinutes > 0 ? hours + " 小时 " + remainMinutes + " 分钟" : hours + " 小时";
        }
        long days = hours / 24;
        long remainHours = hours % 24;
        return remainHours > 0 ? days + " 天 " + remainHours + " 小时" : days + " 天";
    }

    private String safeText(String value) {
        return value == null || value.isBlank() ? "未填写" : value;
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.length() < 11) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}

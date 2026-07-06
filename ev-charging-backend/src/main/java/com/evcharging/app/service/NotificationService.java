package com.evcharging.app.service;

import com.evcharging.app.domain.entity.ChargingOrder;
import com.evcharging.app.domain.entity.User;
import com.evcharging.app.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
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
        return switch (alertType.toUpperCase()) {
            case "OVERVOLTAGE" -> "过压告警";
            case "OVERCURRENT" -> "过流告警";
            case "OVERTEMP" -> "过温告警";
            case "FAULT" -> "设备故障";
            case "OFFLINE" -> "设备离线";
            case "DISCONNECT" -> "充电中断";
            default -> alertType;
        };
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.length() < 11) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}

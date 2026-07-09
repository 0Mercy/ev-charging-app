package com.evcharging.app.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class MqttCommandService {

    private static final String BROKER_URL = "tcp://broker.emqx.io:1883";
    private static final String CLIENT_ID = "ev-charging-cmd-" + System.currentTimeMillis();

    private MqttClient mqttClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @PostConstruct
    public void init() {
        try {
            mqttClient = new MqttClient(BROKER_URL, CLIENT_ID, new MemoryPersistence());
            MqttConnectOptions options = new MqttConnectOptions();
            options.setAutomaticReconnect(true);
            options.setCleanSession(true);
            options.setConnectionTimeout(10);
            mqttClient.connect(options);
            System.out.println("[MQTT Command] Connected to broker: " + BROKER_URL);
        } catch (Exception e) {
            System.err.println("[MQTT Command] Failed to connect: " + e.getMessage());
        }
    }

    /**
     * 向指定充电桩发送控制指令 (start / stop)
     */
    public void sendCommand(String pileId, String command) {
        try {
            String topic = "evcharging/" + pileId + "/command";
            String payload = objectMapper.writeValueAsString(Map.of(
                    "cmd", command,
                    "timestamp", System.currentTimeMillis()
            ));

            MqttMessage message = new MqttMessage(payload.getBytes());
            message.setQos(1);
            mqttClient.publish(topic, message);
            System.out.println("[MQTT Command] Sent to " + topic + ": " + payload);
        } catch (Exception e) {
            System.err.println("[MQTT Command] Send failed: " + e.getMessage());
        }
    }

    /**
     * 远程重启充电桩
     */
    public void rebootPile(String pileId) {
        sendCommandWithPayload(pileId, "reboot", Map.of(
                "reason", "manual_reboot",
                "operator", "admin"
        ));
    }

    /**
     * 远程固件升级
     * @param pileId 充电桩ID
     * @param firmwareVersion 固件版本号
     * @param firmwareUrl 固件下载地址
     */
    public void updatePileFirmware(String pileId, String firmwareVersion, String firmwareUrl) {
        sendCommandWithPayload(pileId, "firmware_update", Map.of(
                "version", firmwareVersion,
                "url", firmwareUrl,
                "md5", "placeholder_md5_checksum"
        ));
    }

    /**
     * 设置充电桩参数
     * @param pileId 充电桩ID
     * @param params 参数键值对 (如 maxPower, maxCurrent, timeout 等)
     */
    public void setPileParams(String pileId, Map<String, Object> params) {
        sendCommandWithPayload(pileId, "set_params", params);
    }

    /**
     * 启用/停用充电桩
     * @param pileId 充电桩ID
     * @param enable true=启用, false=停用
     */
    public void enablePile(String pileId, boolean enable) {
        sendCommandWithPayload(pileId, "set_enable", Map.of("enable", enable));
    }

    /**
     * 发送带自定义 payload 的指令
     */
    private void sendCommandWithPayload(String pileId, String command, Map<String, Object> payload) {
        try {
            String topic = "evcharging/" + pileId + "/command";
            Map<String, Object> commandPayload = new LinkedHashMap<>(payload);
            commandPayload.put("cmd", command);
            commandPayload.put("timestamp", System.currentTimeMillis());

            String json = objectMapper.writeValueAsString(commandPayload);
            MqttMessage message = new MqttMessage(json.getBytes());
            message.setQos(1);
            mqttClient.publish(topic, message);
            System.out.println("[MQTT Command] Sent to " + topic + ": " + json);
        } catch (Exception e) {
            System.err.println("[MQTT Command] Send failed: " + e.getMessage());
            throw new RuntimeException("MQTT 指令发送失败: " + e.getMessage());
        }
    }

    @PreDestroy
    public void destroy() {
        try {
            if (mqttClient != null && mqttClient.isConnected()) {
                mqttClient.disconnect();
            }
        } catch (Exception e) {
            // ignore
        }
    }
}

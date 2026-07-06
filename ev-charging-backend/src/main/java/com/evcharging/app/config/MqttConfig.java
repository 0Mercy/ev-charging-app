package com.evcharging.app.config;

import com.evcharging.app.domain.entity.ChargingPile;
import com.evcharging.app.repository.ChargingPileRepository;
import com.evcharging.app.service.AlertService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.integration.annotation.ServiceActivator;
import org.springframework.integration.channel.DirectChannel;
import org.springframework.integration.core.MessageProducer;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;
import org.springframework.integration.mqtt.support.DefaultPahoMessageConverter;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Configuration
@ConditionalOnProperty(name = "mqtt.enabled", havingValue = "true", matchIfMissing = true)
public class MqttConfig {

    @Autowired
    private SimpMessagingTemplate simpMessagingTemplate;

    @Autowired
    private RawWebSocketHandler rawWebSocketHandler;

    @Autowired
    private ChargingPileRepository pileRepository;

    @Autowired
    private com.evcharging.app.repository.ChargingOrderRepository orderRepository;

    @Autowired
    private AlertService alertService;

    @Autowired
    private com.evcharging.app.service.NotificationService notificationService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final String BROKER_URL = "tcp://broker.emqx.io:1883";
    private static final String CLIENT_ID = "ev-charging-server-prototype-" + System.currentTimeMillis();

    static String brokerUrl() {
        return BROKER_URL;
    }

    static String clientId() {
        return CLIENT_ID;
    }

    @Bean
    public MessageChannel mqttInputChannel() {
        return new DirectChannel();
    }

    @Bean
    public MessageProducer inbound() {
        MqttPahoMessageDrivenChannelAdapter adapter =
                new MqttPahoMessageDrivenChannelAdapter(BROKER_URL, CLIENT_ID,
                        "evcharging/+/data", "evcharging/+/heartbeat", "evcharging/+/alert");
        adapter.setCompletionTimeout(5000);
        adapter.setConverter(new DefaultPahoMessageConverter());
        adapter.setQos(1);
        adapter.setOutputChannel(mqttInputChannel());
        return adapter;
    }

    @Bean
    @ServiceActivator(inputChannel = "mqttInputChannel")
    public MessageHandler handler() {
        return new MessageHandler() {
            @Override
            public void handleMessage(Message<?> message) throws MessagingException {
                String topic = message.getHeaders().get("mqtt_receivedTopic").toString();
                String payload = message.getPayload().toString();

                String[] parts = topic.split("/");
                if (parts.length < 3) return;
                String pileId = parts[1];
                String type = parts[2]; // data / heartbeat / alert

                switch (type) {
                    case "data":
                        handleChargingData(pileId, payload);
                        break;
                    case "heartbeat":
                        handleHeartbeat(pileId, payload);
                        break;
                    case "alert":
                        handleAlert(pileId, payload);
                        break;
                    default:
                        System.out.println("[MQTT] Unknown topic type: " + type);
                }
            }
        };
    }

    private void handleChargingData(String pileId, String payload) {
        System.out.println("[MQTT] Charging data from " + pileId + ": " + payload);

        try {
            JsonNode node = objectMapper.readTree(payload);
            
            // 计算预估剩余时间
            Integer estimatedMinutes = null;
            if (node.has("voltage") && node.has("current") && node.has("energy")) {
                try {
                    BigDecimal voltage = new BigDecimal(node.get("voltage").asText());
                    BigDecimal current = new BigDecimal(node.get("current").asText());
                    BigDecimal currentEnergy = new BigDecimal(node.get("energy").asText());
                    
                    // 假设目标充电量为 60 kWh (可根据订单或桩配置调整)
                    BigDecimal targetEnergy = new BigDecimal("60");
                    BigDecimal remainingKwh = targetEnergy.subtract(currentEnergy);
                    
                    if (remainingKwh.compareTo(BigDecimal.ZERO) > 0) {
                        // 当前充电功率 (kW) = 电压 × 电流 / 1000
                        BigDecimal chargingPowerKw = voltage.multiply(current)
                            .divide(new BigDecimal("1000"), 4, java.math.RoundingMode.HALF_UP);
                        
                        if (chargingPowerKw.compareTo(BigDecimal.ZERO) > 0) {
                            // 预估剩余时间 (分钟) = 剩余电量 / 充电功率 × 60
                            BigDecimal estimatedHours = remainingKwh.divide(chargingPowerKw, 4, java.math.RoundingMode.HALF_UP);
                            estimatedMinutes = estimatedHours.multiply(new BigDecimal("60"))
                                .setScale(0, java.math.RoundingMode.HALF_UP).intValue();
                        }
                    } else {
                        estimatedMinutes = 0; // 已充满
                    }
                } catch (Exception calcError) {
                    System.err.println("[MQTT] 预估剩余时间计算失败: " + calcError.getMessage());
                }
            }
            
            // 将预估时间追加到 JSON 中
            String enrichedPayload = payload;
            if (estimatedMinutes != null) {
                try {
                    com.fasterxml.jackson.databind.node.ObjectNode enrichedNode = 
                        (com.fasterxml.jackson.databind.node.ObjectNode) node;
                    enrichedNode.put("estimatedMinutes", estimatedMinutes);
                    enrichedPayload = objectMapper.writeValueAsString(enrichedNode);
                } catch (Exception e) {
                    System.err.println("[MQTT] 追加预估时间失败: " + e.getMessage());
                }
            }

            // Push to STOMP clients (web admin)
            simpMessagingTemplate.convertAndSend("/topic/pile/" + pileId, enrichedPayload);

            // Push to raw WebSocket clients by pileId (station monitoring)
            rawWebSocketHandler.pushToPile(pileId, enrichedPayload);

            // Push to raw WebSocket clients by orderId (user charging monitor)
            var activeOrders = orderRepository.findByPileIdAndStatus(pileId, 0); // status=0: 进行中
            for (var order : activeOrders) {
                rawWebSocketHandler.pushToOrder(order.getOrderId(), enrichedPayload);
            }

            // Update pile's real-time metrics in DB
            pileRepository.findById(pileId).ifPresent(pile -> {
                if (node.has("power")) {
                    pile.setCurrentPower(new BigDecimal(node.get("power").asText()));
                }
                if (node.has("voltage")) {
                    pile.setCurrentVoltage(new BigDecimal(node.get("voltage").asText()));
                }
                if (node.has("current")) {
                    pile.setCurrentCurrent(new BigDecimal(node.get("current").asText()));
                }
                if (node.has("energy")) {
                    pile.setAccumulatedEnergy(new BigDecimal(node.get("energy").asText()));
                }
                pileRepository.save(pile);
            });
        } catch (Exception e) {
            // 解析失败时回退到原始推送
            System.err.println("[MQTT] Failed to process charging data: " + e.getMessage());
            simpMessagingTemplate.convertAndSend("/topic/pile/" + pileId, payload);
            rawWebSocketHandler.pushToPile(pileId, payload);
        }
    }

    private void handleHeartbeat(String pileId, String payload) {
        // Update last heartbeat time
        pileRepository.findById(pileId).ifPresent(pile -> {
            pile.setLastHeartbeat(LocalDateTime.now());
            try {
                JsonNode node = objectMapper.readTree(payload);
                if (node.has("status")) {
                    String status = node.get("status").asText();
                    switch (status) {
                        case "idle" -> pile.setStatus(0);
                        case "charging" -> pile.setStatus(1);
                        case "fault" -> pile.setStatus(2);
                    }
                }
            } catch (Exception e) {
                // ignore parse error
            }
            pileRepository.save(pile);
        });
    }

    private void handleAlert(String pileId, String payload) {
        System.out.println("[MQTT] ALERT from " + pileId + ": " + payload);
        try {
            JsonNode node = objectMapper.readTree(payload);
            String alertType = node.has("type") ? node.get("type").asText() : "UNKNOWN";
            String msg = node.has("message") ? node.get("message").asText() : payload;
            alertService.createAlert(pileId, alertType, msg);

            // 查询当前充电桩的活跃订单，推送异常通知给用户
            var activeOrders = orderRepository.findByPileIdAndStatus(pileId, 0); // status=0: 进行中
            for (var order : activeOrders) {
                try {
                    notificationService.notifyChargingAlert(
                        order.getUserId(), 
                        pileId, 
                        alertType, 
                        msg
                    );
                } catch (Exception notifyError) {
                    System.err.println("[通知] 异常告警推送失败: " + notifyError.getMessage());
                }
            }
        } catch (Exception e) {
            alertService.createAlert(pileId, "UNKNOWN", payload);
        }
    }
}

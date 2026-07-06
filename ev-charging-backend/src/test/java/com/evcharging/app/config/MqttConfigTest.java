package com.evcharging.app.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.integration.mqtt.inbound.MqttPahoMessageDrivenChannelAdapter;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MqttConfigTest {

    @Test
    @DisplayName("MQTT inbound adapter uses a broker URI with scheme")
    void inboundUsesBrokerUriWithScheme() {
        String brokerUrl = MqttConfig.brokerUrl();
        String clientId = MqttConfig.clientId();

        MqttPahoMessageDrivenChannelAdapter adapter =
                new MqttPahoMessageDrivenChannelAdapter(brokerUrl, clientId,
                        "evcharging/+/data", "evcharging/+/heartbeat", "evcharging/+/alert");

        assertTrue(brokerUrl.startsWith("tcp://"));
    }
}

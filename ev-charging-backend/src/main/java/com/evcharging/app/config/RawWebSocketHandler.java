package com.evcharging.app.config;

import com.evcharging.app.domain.entity.ChargingOrder;
import com.evcharging.app.repository.ChargingOrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 原生 WebSocket Handler —— 微信小程序不支持 SockJS/STOMP,
 * 所以需要一个原生 WebSocket 端点来推送实时充电数据.
 *
 * 小程序连接方式:
 *   ws://host:8080/ws/charging?orderId=ORD-XXX       (充电监控, 按订单)
 *   ws://host:8080/ws/charging?pileId=P001           (站点监控, 按充电桩)
 *
 * 服务端通过 pushToOrder() / pushToPile() 向订阅客户端推送数据.
 */
@Component
public class RawWebSocketHandler extends TextWebSocketHandler {

    /** orderId -> sessions */
    private final Map<String, Set<WebSocketSession>> orderSubscriptions = new ConcurrentHashMap<>();

    /** pileId -> sessions */
    private final Map<String, Set<WebSocketSession>> pileSubscriptions = new ConcurrentHashMap<>();

    /** session -> subscription info */
    private final Map<String, SubInfo> sessionInfo = new ConcurrentHashMap<>();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private ChargingOrderRepository orderRepository;

    private record SubInfo(String type, String id) {}

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        String orderId = extractParam(session, "orderId");
        String pileId = extractParam(session, "pileId");

        if (orderId != null) {
            // 验证订单是否存在
            try {
                ChargingOrder order = orderRepository.findById(orderId).orElse(null);
                if (order == null) {
                    try { session.close(new CloseStatus(4000, "订单不存在")); } catch (IOException ignored) {}
                    return;
                }
            } catch (Exception e) {
                try { session.close(new CloseStatus(4000, "验证失败")); } catch (IOException ignored) {}
                return;
            }
            orderSubscriptions.computeIfAbsent(orderId, k -> ConcurrentHashMap.newKeySet()).add(session);
            sessionInfo.put(session.getId(), new SubInfo("order", orderId));
            System.out.println("[WS] Client connected for order: " + orderId);
        } else if (pileId != null) {
            pileSubscriptions.computeIfAbsent(pileId, k -> ConcurrentHashMap.newKeySet()).add(session);
            sessionInfo.put(session.getId(), new SubInfo("pile", pileId));
            System.out.println("[WS] Client connected for pile: " + pileId);
        } else {
            try { session.close(new CloseStatus(4000, "缺少 orderId 或 pileId 参数")); } catch (IOException ignored) {}
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        SubInfo info = sessionInfo.remove(session.getId());
        if (info == null) return;

        if ("order".equals(info.type())) {
            var sessions = orderSubscriptions.get(info.id());
            if (sessions != null) {
                sessions.remove(session);
                if (sessions.isEmpty()) orderSubscriptions.remove(info.id());
            }
        } else if ("pile".equals(info.type())) {
            var sessions = pileSubscriptions.get(info.id());
            if (sessions != null) {
                sessions.remove(session);
                if (sessions.isEmpty()) pileSubscriptions.remove(info.id());
            }
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        // 心跳 ping/pong
        try {
            session.sendMessage(new TextMessage("{\"type\":\"pong\"}"));
        } catch (IOException ignored) {}
    }

    /**
     * 将充电数据推送给订阅了指定 orderId 的客户端
     */
    public void pushToOrder(String orderId, String jsonPayload) {
        var sessions = orderSubscriptions.get(orderId);
        if (sessions == null || sessions.isEmpty()) return;
        sendToSessions(sessions, jsonPayload);
    }

    /**
     * 将充电数据推送给订阅了指定 pileId 的客户端
     */
    public void pushToPile(String pileId, String jsonPayload) {
        var sessions = pileSubscriptions.get(pileId);
        if (sessions == null || sessions.isEmpty()) return;
        sendToSessions(sessions, jsonPayload);
    }

    private void sendToSessions(Set<WebSocketSession> sessions, String jsonPayload) {
        TextMessage msg = new TextMessage(jsonPayload);
        for (WebSocketSession session : sessions) {
            if (session.isOpen()) {
                try {
                    session.sendMessage(msg);
                } catch (IOException e) {
                    System.err.println("[WS] Push failed: " + e.getMessage());
                }
            }
        }
    }

    private String extractParam(WebSocketSession session, String paramName) {
        String query = session.getUri() != null ? session.getUri().getQuery() : null;
        if (query == null) return null;
        for (String param : query.split("&")) {
            if (param.startsWith(paramName + "=")) {
                String val = param.substring(paramName.length() + 1);
                return val != null && !val.isEmpty() ? val : null;
            }
        }
        return null;
    }
}

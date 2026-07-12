package com.evcharging.app.service;

import com.evcharging.app.domain.entity.ChargingOrder;
import com.evcharging.app.domain.entity.ChargingPile;
import com.evcharging.app.domain.entity.ChargingStation;
import com.evcharging.app.domain.entity.User;
import com.evcharging.app.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChargingServiceTest {

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;
    @Mock private ChargingOrderRepository orderRepository;
    @Mock private ChargingPileRepository pileRepository;
    @Mock private ChargingStationRepository stationRepository;
    @Mock private PricingService pricingService;
    @Mock private UserService userService;
    @Mock private MqttCommandService mqttCommandService;
    @Mock private NotificationService notificationService;

    @InjectMocks
    private ChargingService chargingService;

    private User testUser;
    private ChargingPile testPile;
    private ChargingStation testStation;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        testUser = new User();
        testUser.setId(1L);
        testUser.setOpenId("test_openid");
        testUser.setNickname("Test User");
        testUser.setBalance(new BigDecimal("500.00"));

        testStation = new ChargingStation();
        testStation.setStationId("ST-TEST");
        testStation.setName("Test Station");
        testStation.setServiceFee(new BigDecimal("0.30"));

        testPile = new ChargingPile();
        testPile.setPileId("P-TEST-001");
        testPile.setStationId("ST-TEST");
        testPile.setPileName("Test Pile 1");
        testPile.setStatus(0);
        testPile.setPowerRating(new BigDecimal("60"));
        testPile.setAccumulatedEnergy(new BigDecimal("100.0000"));
    }

    @Test
    @DisplayName("正常启动充电: 空闲桩 -> 创建订单 -> 桩状态变为充电中")
    void testStartChargingSuccess() {
        when(valueOperations.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class)))
                .thenReturn(true);
        when(pileRepository.findById("P-TEST-001")).thenReturn(Optional.of(testPile));
        when(orderRepository.save(any(ChargingOrder.class))).thenAnswer(inv -> {
            ChargingOrder o = inv.getArgument(0);
            if (o.getOrderId() == null) o.setOrderId("ORD-ABC12345");
            return o;
        });

        ChargingOrder order = chargingService.startCharging("P-TEST-001", 1L);

        assertNotNull(order);
        assertEquals(0, order.getStatus());
        assertEquals(1, testPile.getStatus(), "桩应为充电中");
        assertNotNull(order.getStartElectricity(), "应记录开始电表读数");
        verify(mqttCommandService).sendCommand("P-TEST-001", "start");
    }

    @Test
    @DisplayName("对非空闲桩启动充电应抛出异常")
    void testStartChargingOnBusyPile() {
        testPile.setStatus(1); // 充电中
        when(valueOperations.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class)))
                .thenReturn(true);
        when(pileRepository.findById("P-TEST-001")).thenReturn(Optional.of(testPile));

        Exception ex = assertThrows(RuntimeException.class, () ->
                chargingService.startCharging("P-TEST-001", 1L)
        );
        assertTrue(ex.getMessage().contains("不可用"));
    }

    @Test
    @DisplayName("停止充电: 结算费用 -> 释放桩 -> 订单状态变为待支付")
    void testStopCharging() {
        ChargingOrder order = new ChargingOrder();
        order.setOrderId("ORD-TEST");
        order.setUserId(1L);
        order.setPileId("P-TEST-001");
        order.setStationId("ST-TEST");
        order.setStartTime(LocalDateTime.now().minusHours(1));
        order.setStatus(0);
        order.setStartElectricity(new BigDecimal("100.0000"));

        when(orderRepository.findById("ORD-TEST")).thenReturn(Optional.of(order));
        when(pileRepository.findById("P-TEST-001")).thenReturn(Optional.of(testPile));

        // Update accumulated energy on pile
        testPile.setAccumulatedEnergy(new BigDecimal("110.0000"));

        when(stationRepository.findById("ST-TEST")).thenReturn(Optional.of(testStation));

        Map<String, Object> feeDetail = new LinkedHashMap<>();
        feeDetail.put("electricityFee", new BigDecimal("7.50"));
        feeDetail.put("serviceFee", new BigDecimal("3.00"));
        feeDetail.put("totalKwh", new BigDecimal("10.00"));
        feeDetail.put("periods", new ArrayList<>());
        when(pricingService.calculateFeeDetail(anyString(), any(), any(), any(BigDecimal.class), any(BigDecimal.class)))
                .thenReturn(feeDetail);

        ChargingOrder stopped = chargingService.stopCharging("ORD-TEST");

        assertEquals(1, stopped.getStatus(), "订单应为待支付");
        assertNotNull(stopped.getEndElectricity());
        assertEquals(0, new BigDecimal("7.50").compareTo(stopped.getElectricityFee()));
        assertEquals(0, new BigDecimal("3.00").compareTo(stopped.getServiceFee()));
        assertEquals(0, new BigDecimal("10.50").compareTo(stopped.getTotalFee()));
        assertTrue(stopped.getCarbonEmission().compareTo(BigDecimal.ZERO) > 0);

        assertEquals(0, testPile.getStatus(), "桩应恢复为空闲");
        verify(redisTemplate).delete("lock:pile:P-TEST-001");
        verify(mqttCommandService).sendCommand("P-TEST-001", "stop");
    }

    @Test
    @DisplayName("支付订单: 扣减余额 -> 状态变为已完成")
    void testPayOrder() {
        ChargingOrder order = new ChargingOrder();
        order.setOrderId("ORD-TEST");
        order.setUserId(1L);
        order.setStatus(1); // 待支付
        order.setTotalFee(new BigDecimal("50.00"));

        when(orderRepository.findById("ORD-TEST")).thenReturn(Optional.of(order));
        doNothing().when(userService).deductBalance(1L, new BigDecimal("50.00"));
        when(orderRepository.save(any(ChargingOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        ChargingOrder paid = chargingService.payOrder("ORD-TEST");

        assertNotNull(paid);
        assertEquals(2, paid.getStatus());
        assertNotNull(paid.getPayTime());
        verify(userService).deductBalance(1L, new BigDecimal("50.00"));
    }

    @Test
    @DisplayName("余额不足时支付应抛出异常")
    void testPayOrderInsufficientBalance() {
        ChargingOrder order = new ChargingOrder();
        order.setOrderId("ORD-TEST");
        order.setUserId(1L);
        order.setStatus(1);
        order.setTotalFee(new BigDecimal("50.00"));

        when(orderRepository.findById("ORD-TEST")).thenReturn(Optional.of(order));
        doThrow(new RuntimeException("余额不足")).when(userService).deductBalance(anyLong(), any(BigDecimal.class));

        assertThrows(RuntimeException.class, () -> chargingService.payOrder("ORD-TEST"));
    }

    @Test
    @DisplayName("Redis锁已被占用时启动充电应抛出异常")
    void testStartChargingLockFailure() {
        when(valueOperations.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class)))
                .thenReturn(false);

        Exception ex = assertThrows(RuntimeException.class, () ->
                chargingService.startCharging("P-TEST-001", 1L)
        );
        assertTrue(ex.getMessage().contains("正在使用中") || ex.getMessage().contains("锁定"));
    }

    @Test
    @DisplayName("管理端取消进行中异常订单应释放充电桩和锁")
    void testCancelAbnormalChargingOrder() {
        ChargingOrder order = new ChargingOrder();
        order.setOrderId("ORD-ABNORMAL");
        order.setPileId("P-TEST-001");
        order.setStatus(0);
        testPile.setStatus(1);

        when(orderRepository.findById("ORD-ABNORMAL")).thenReturn(Optional.of(order));
        when(orderRepository.save(order)).thenReturn(order);
        when(pileRepository.findById("P-TEST-001")).thenReturn(Optional.of(testPile));

        ChargingOrder cancelled = chargingService.cancelAbnormalOrder("ORD-ABNORMAL");

        assertEquals(3, cancelled.getStatus());
        assertNotNull(cancelled.getEndTime());
        assertEquals(0, testPile.getStatus());
        verify(redisTemplate).delete("lock:pile:P-TEST-001");
        verify(mqttCommandService).sendCommand("P-TEST-001", "stop");
    }

    @Test
    @DisplayName("管理端不能取消已完成订单")
    void testCannotCancelCompletedOrder() {
        ChargingOrder order = new ChargingOrder();
        order.setOrderId("ORD-COMPLETED");
        order.setStatus(2);
        when(orderRepository.findById("ORD-COMPLETED")).thenReturn(Optional.of(order));

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> chargingService.cancelAbnormalOrder("ORD-COMPLETED")
        );

        assertTrue(ex.getMessage().contains("仅进行中或待支付"));
        verify(orderRepository, never()).save(any(ChargingOrder.class));
    }
}

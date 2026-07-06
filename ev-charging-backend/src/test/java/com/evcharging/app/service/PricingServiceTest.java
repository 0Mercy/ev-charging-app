package com.evcharging.app.service;

import com.evcharging.app.domain.entity.PricingRule;
import com.evcharging.app.repository.PricingRuleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PricingServiceTest {

    @Mock
    private PricingRuleRepository pricingRuleRepository;

    @InjectMocks
    private PricingService pricingService;

    @BeforeEach
    void setUp() {
        lenient().when(pricingRuleRepository.findByStationId(anyString())).thenReturn(Collections.emptyList());
    }

    @Test
    @DisplayName("全在谷时段充电 - 应全部按谷价计费")
    void testAllValleyPeriod() {
        // 谷时段: 21:00-08:00, 电价 0.45 元/度
        LocalDateTime start = LocalDateTime.of(2026, 6, 15, 3, 0, 0);  // 凌晨3点
        LocalDateTime end   = LocalDateTime.of(2026, 6, 15, 4, 0, 0);  // 凌晨4点

        BigDecimal totalKwh = new BigDecimal("10.00");    // 充了10度电
        BigDecimal serviceFee = new BigDecimal("0.30");   // 服务费0.3元/度

        BigDecimal[] result = pricingService.calculateFee("ST001", start, end, totalKwh, serviceFee);

        // 电费 = 10kWh × 0.45 = 4.50
        assertEquals(0, new BigDecimal("4.50").compareTo(result[0]),
                "电费应为 4.50, 实际: " + result[0]);
        // 服务费 = 10kWh × 0.30 = 3.00
        assertEquals(0, new BigDecimal("3.00").compareTo(result[1]),
                "服务费应为 3.00, 实际: " + result[1]);
        // 总充电量
        assertEquals(0, new BigDecimal("10.00").compareTo(result[2]));
    }

    @Test
    @DisplayName("全在峰时段充电 - 应全部按峰价计费")
    void testAllPeakPeriod() {
        LocalDateTime start = LocalDateTime.of(2026, 6, 15, 9, 0, 0);   // 上午9点 (峰)
        LocalDateTime end   = LocalDateTime.of(2026, 6, 15, 10, 0, 0);  // 上午10点 (峰)

        BigDecimal totalKwh = new BigDecimal("20.00");
        BigDecimal serviceFee = new BigDecimal("0.30");

        BigDecimal[] result = pricingService.calculateFee("ST001", start, end, totalKwh, serviceFee);

        // 电费 = 20kWh × 1.20 = 24.00
        assertEquals(0, new BigDecimal("24.00").compareTo(result[0]),
                "峰时电费应为 24.00, 实际: " + result[0]);
    }

    @Test
    @DisplayName("跨时段充电: 从谷时段跨到峰时段 - 应按比例分配")
    void testCrossPeriodBilling() {
        // 07:00-09:00: 7点是谷(21-08), 8点后是峰(08-12)
        // 谷1小时 + 峰1小时 = 各占50%
        LocalDateTime start = LocalDateTime.of(2026, 6, 15, 7, 0, 0);
        LocalDateTime end   = LocalDateTime.of(2026, 6, 15, 9, 0, 0);

        BigDecimal totalKwh = new BigDecimal("30.00");
        BigDecimal serviceFee = new BigDecimal("0.30");

        BigDecimal[] result = pricingService.calculateFee("ST001", start, end, totalKwh, serviceFee);

        // 50% × 30kWh × 0.45 = 6.75 (谷)
        // 50% × 30kWh × 1.20 = 18.00 (峰)
        // 合计 = 24.75
        assertEquals(0, new BigDecimal("24.75").compareTo(result[0]),
                "跨时段电费应为 24.75, 实际: " + result[0]);
    }

    @Test
    @DisplayName("使用数据库自定义规则计费")
    void testCustomPricingRules() {
        // 模拟数据库返回自定义规则: 峰 0.90, 谷 0.30
        PricingRule peakRule = new PricingRule();
        peakRule.setPeriodName("峰");
        peakRule.setStartHour(8);
        peakRule.setEndHour(20);
        peakRule.setPricePerKwh(new BigDecimal("0.90"));

        PricingRule valleyRule = new PricingRule();
        valleyRule.setPeriodName("谷");
        valleyRule.setStartHour(20);
        valleyRule.setEndHour(8);
        valleyRule.setPricePerKwh(new BigDecimal("0.30"));

        when(pricingRuleRepository.findByStationId("ST002"))
                .thenReturn(List.of(peakRule, valleyRule));

        LocalDateTime start = LocalDateTime.of(2026, 6, 15, 10, 0, 0);
        LocalDateTime end   = LocalDateTime.of(2026, 6, 15, 11, 0, 0);

        BigDecimal[] result = pricingService.calculateFee("ST002", start, end,
                new BigDecimal("10.00"), new BigDecimal("0.35"));

        // 全在峰时段(8-20), 自定义峰价 0.90
        assertEquals(0, new BigDecimal("9.00").compareTo(result[0]),
                "自定义峰价电费应为 9.00, 实际: " + result[0]);
        // 服务费
        assertEquals(0, new BigDecimal("3.50").compareTo(result[1]));
    }

    @Test
    @DisplayName("零时长充电 - 应返回零费用")
    void testZeroDuration() {
        LocalDateTime same = LocalDateTime.of(2026, 6, 15, 12, 0, 0);
        BigDecimal[] result = pricingService.calculateFee("ST001", same, same,
                BigDecimal.ZERO, BigDecimal.ZERO);

        assertEquals(0, BigDecimal.ZERO.compareTo(result[0]), "电费应为 0");
        assertEquals(0, BigDecimal.ZERO.compareTo(result[1]), "服务费应为 0");
        assertEquals(0, BigDecimal.ZERO.compareTo(result[2]), "充电量应为 0");
    }

    @Test
    @DisplayName("getPeriodName 应返回正确的时段名称")
    void testGetPeriodName() {
        assertEquals("峰", pricingService.getPeriodName(9));   // 09:00 峰
        assertEquals("平", pricingService.getPeriodName(14));  // 14:00 平
        assertEquals("谷", pricingService.getPeriodName(3));   // 03:00 谷
    }
}

package com.evcharging.app.service;

import com.evcharging.app.domain.dto.FinanceReportDTO;
import com.evcharging.app.domain.entity.ChargingOrder;
import com.evcharging.app.domain.entity.ChargingStation;
import com.evcharging.app.repository.ChargingOrderRepository;
import com.evcharging.app.repository.ChargingStationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinanceServiceTest {

    @Mock
    private ChargingOrderRepository orderRepository;

    @Mock
    private ChargingStationRepository stationRepository;

    @InjectMocks
    private FinanceService financeService;

    @Test
    @DisplayName("Hourly usage aggregates completed orders by start hour")
    void getHourlyUsageAggregatesCompletedOrders() {
        ChargingOrder completedA = completedOrder("ORD-A", 9, "8.50", "30.00", "18.00");
        ChargingOrder completedB = completedOrder("ORD-B", 9, "5.50", "20.00", "12.00");
        ChargingOrder pending = completedOrder("ORD-C", 10, "3.00", "10.00", "6.00");
        pending.setStatus(1);

        ChargingStation station = new ChargingStation();
        station.setStationId("ST001");
        station.setTotalPiles(20);

        when(orderRepository.findByStartTimeBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(completedA, completedB, pending));
        when(stationRepository.findAll()).thenReturn(List.of(station));

        List<FinanceReportDTO.HourlyUsage> usage = financeService.getHourlyUsage("2026-06-19");

        assertEquals(24, usage.size());
        FinanceReportDTO.HourlyUsage hour9 = usage.get(9);
        assertEquals(9, hour9.getHour());
        assertEquals(2, hour9.getOrders());
        assertEquals(0, new BigDecimal("14.00").compareTo(hour9.getTotalEnergy()));
        assertEquals(0, new BigDecimal("50.00").compareTo(hour9.getRevenue()));
        assertEquals(0, new BigDecimal("10.00").compareTo(hour9.getUtilizationRate()));

        FinanceReportDTO.HourlyUsage hour10 = usage.get(10);
        assertEquals(0, hour10.getOrders());
        assertEquals(0, BigDecimal.ZERO.compareTo(hour10.getTotalEnergy()));
    }

    private ChargingOrder completedOrder(String orderId, int hour, String kwh, String fee, String electricityFee) {
        ChargingOrder order = new ChargingOrder();
        order.setOrderId(orderId);
        order.setUserId(1L);
        order.setPileId("P001");
        order.setStationId("ST001");
        order.setStartTime(LocalDateTime.of(2026, 6, 19, hour, 15));
        order.setStatus(2);
        order.setTotalElectricity(new BigDecimal(kwh));
        order.setTotalFee(new BigDecimal(fee));
        order.setElectricityFee(new BigDecimal(electricityFee));
        return order;
    }
}

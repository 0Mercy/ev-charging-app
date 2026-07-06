package com.evcharging.app.controller;

import com.evcharging.app.config.AuthContext;
import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.dto.MonthlyStatisticsDTO;
import com.evcharging.app.domain.entity.ChargingOrder;
import com.evcharging.app.service.ChargingService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/order")
public class OrderController {

    private final ChargingService chargingService;

    public OrderController(ChargingService chargingService) {
        this.chargingService = chargingService;
    }

    @GetMapping("/list")
    public ApiResult<List<ChargingOrder>> listOrders(HttpServletRequest request) {
        Long userId = AuthContext.currentUserId(request);
        return ApiResult.ok(chargingService.getUserOrders(userId));
    }

    @GetMapping("/{orderId}")
    public ApiResult<ChargingOrder> getOrder(@PathVariable String orderId, HttpServletRequest request) {
        Long userId = AuthContext.currentUserId(request);
        try {
            return ApiResult.ok(chargingService.getOrderForUser(orderId, userId));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @PostMapping("/pay")
    public ApiResult<ChargingOrder> payOrder(@RequestBody Map<String, String> body, HttpServletRequest request) {
        Long userId = AuthContext.currentUserId(request);
        String orderId = body.get("orderId");
        try {
            return ApiResult.ok(chargingService.payOrder(orderId, userId));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @GetMapping("/statistics")
    public ApiResult<MonthlyStatisticsDTO> getMonthlyStatistics(
            @RequestParam(required = false) String month,
            HttpServletRequest request) {
        Long userId = AuthContext.currentUserId(request);
        try {
            String targetMonth = (month == null || month.isBlank()) ? YearMonth.now().toString() : month;
            return ApiResult.ok(chargingService.getMonthlyStatistics(userId, targetMonth));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }
}

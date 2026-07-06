package com.evcharging.app.controller;

import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.entity.AlertRecord;
import com.evcharging.app.domain.entity.ChargingPile;
import com.evcharging.app.domain.entity.PricingRule;
import com.evcharging.app.repository.ChargingOrderRepository;
import com.evcharging.app.repository.ChargingPileRepository;
import com.evcharging.app.repository.PricingRuleRepository;
import com.evcharging.app.service.AlertService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    @Autowired
    private ChargingPileRepository pileRepository;

    @Autowired
    private ChargingOrderRepository orderRepository;

    @Autowired
    private PricingRuleRepository pricingRuleRepository;

    @Autowired
    private AlertService alertService;

    /**
     * 运营数据看板: 今日订单数、今日营收、桩状态统计
     */
    @GetMapping("/dashboard")
    public ApiResult<Map<String, Object>> dashboard() {
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LocalDateTime todayEnd = todayStart.plusDays(1);

        long todayOrders = orderRepository.countByDateRange(todayStart, todayEnd);
        BigDecimal todayRevenue = orderRepository.sumRevenueByDateRange(todayStart, todayEnd);

        List<ChargingPile> allPiles = pileRepository.findAll();
        long idle = allPiles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 0).count();
        long charging = allPiles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 1).count();
        long fault = allPiles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 2).count();
        long offline = allPiles.stream().filter(p -> p.getStatus() != null && p.getStatus() == 3).count();

        Map<String, Object> data = new HashMap<>();
        data.put("todayOrders", todayOrders);
        data.put("todayRevenue", todayRevenue);
        data.put("totalPiles", allPiles.size());
        data.put("idlePiles", idle);
        data.put("chargingPiles", charging);
        data.put("faultPiles", fault);
        data.put("offlinePiles", offline);

        return ApiResult.ok(data);
    }

    // ========== 计费规则管理 ==========

    /**
     * 获取某站点的计费规则
     */
    @GetMapping("/pricing/{stationId}")
    public ApiResult<List<PricingRule>> getPricingRules(@PathVariable String stationId) {
        return ApiResult.ok(pricingRuleRepository.findByStationId(stationId));
    }

    /**
     * 新增计费规则
     */
    @PostMapping("/pricing")
    public ApiResult<PricingRule> addPricingRule(@RequestBody PricingRule rule) {
        return ApiResult.ok(pricingRuleRepository.save(rule));
    }

    /**
     * 删除计费规则
     */
    @DeleteMapping("/pricing/{ruleId}")
    public ApiResult<Void> deletePricingRule(@PathVariable Long ruleId) {
        pricingRuleRepository.deleteById(ruleId);
        return ApiResult.ok();
    }

    // ========== 告警管理 ==========

    /**
     * 获取未处理告警列表
     */
    @GetMapping("/alerts")
    public ApiResult<List<AlertRecord>> getAlerts() {
        return ApiResult.ok(alertService.getUnresolvedAlerts());
    }

    /**
     * 处理告警
     */
    @PostMapping("/alerts/{alertId}/resolve")
    public ApiResult<Void> resolveAlert(@PathVariable Long alertId) {
        alertService.resolveAlert(alertId);
        return ApiResult.ok();
    }
}

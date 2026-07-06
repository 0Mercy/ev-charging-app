package com.evcharging.app.controller;

import com.evcharging.app.config.AdminAuthContext;
import com.evcharging.app.config.AdminRoleGuard;
import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.dto.FinanceReportDTO;
import com.evcharging.app.service.FinanceService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/finance")
public class FinanceController {

    private final FinanceService financeService;

    public FinanceController(FinanceService financeService) {
        this.financeService = financeService;
    }

    @GetMapping("/daily")
    public ApiResult<FinanceReportDTO.DailyReport> getDailyReport(@RequestParam String date,
                                                                  HttpServletRequest request) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "FINANCE");
            return ApiResult.ok(financeService.getDailyReport(date));
        } catch (Exception e) {
            return ApiResult.fail("获取日报表失败: " + e.getMessage());
        }
    }

    @GetMapping("/monthly")
    public ApiResult<FinanceReportDTO.MonthlyReport> getMonthlyReport(@RequestParam String month,
                                                                      HttpServletRequest request) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "FINANCE");
            return ApiResult.ok(financeService.getMonthlyReport(month));
        } catch (Exception e) {
            return ApiResult.fail("获取月报表失败: " + e.getMessage());
        }
    }

    @GetMapping("/station-revenue")
    public ApiResult<List<FinanceReportDTO.StationRevenue>> getStationRevenue(@RequestParam String startDate,
                                                                              @RequestParam String endDate,
                                                                              HttpServletRequest request) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "FINANCE");
            return ApiResult.ok(financeService.getStationRevenue(startDate, endDate));
        } catch (Exception e) {
            return ApiResult.fail("获取站点营收失败: " + e.getMessage());
        }
    }

    @GetMapping("/hourly-usage")
    public ApiResult<List<FinanceReportDTO.HourlyUsage>> getHourlyUsage(@RequestParam String date,
                                                                        HttpServletRequest request) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "FINANCE", "OPS");
            return ApiResult.ok(financeService.getHourlyUsage(date));
        } catch (Exception e) {
            return ApiResult.fail("获取分时段充电量失败: " + e.getMessage());
        }
    }
}

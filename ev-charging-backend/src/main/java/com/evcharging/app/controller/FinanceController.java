package com.evcharging.app.controller;

import com.evcharging.app.config.AdminAuthContext;
import com.evcharging.app.config.AdminRoleGuard;
import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.dto.FinanceReportDTO;
import com.evcharging.app.service.AdminRequestValidator;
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
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "FINANCE");
        AdminRequestValidator.validateDate(date, "日报日期");
        return ApiResult.ok(financeService.getDailyReport(date));
    }

    @GetMapping("/monthly")
    public ApiResult<FinanceReportDTO.MonthlyReport> getMonthlyReport(@RequestParam String month,
                                                                      HttpServletRequest request) {
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "FINANCE");
        AdminRequestValidator.validateMonth(month, "月报月份");
        return ApiResult.ok(financeService.getMonthlyReport(month));
    }

    @GetMapping("/station-revenue")
    public ApiResult<List<FinanceReportDTO.StationRevenue>> getStationRevenue(@RequestParam String startDate,
                                                                              @RequestParam String endDate,
                                                                              HttpServletRequest request) {
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "FINANCE");
        AdminRequestValidator.validateDateRange(startDate, endDate, "站点营收");
        return ApiResult.ok(financeService.getStationRevenue(startDate, endDate));
    }

    @GetMapping("/hourly-usage")
    public ApiResult<List<FinanceReportDTO.HourlyUsage>> getHourlyUsage(@RequestParam String date,
                                                                        HttpServletRequest request) {
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "FINANCE", "OPS");
        AdminRequestValidator.validateDate(date, "分时统计日期");
        return ApiResult.ok(financeService.getHourlyUsage(date));
    }

    @GetMapping("/utilization-heatmap")
    public ApiResult<List<FinanceReportDTO.StationUtilizationHeatmap>> getStationUtilizationHeatmap(
            @RequestParam String date,
            HttpServletRequest request) {
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "FINANCE", "OPS");
        AdminRequestValidator.validateDate(date, "热力图统计日期");
        return ApiResult.ok(financeService.getStationUtilizationHeatmap(date));
    }

    @GetMapping("/snapshot")
    public ApiResult<FinanceReportDTO.OperationsSnapshot> getOperationsSnapshot(@RequestParam String dailyDate,
                                                                                @RequestParam String month,
                                                                                @RequestParam String startDate,
                                                                                @RequestParam String endDate,
                                                                                @RequestParam String usageDate,
                                                                                HttpServletRequest request) {
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "FINANCE");
        AdminRequestValidator.validateDate(dailyDate, "日报日期");
        AdminRequestValidator.validateMonth(month, "月趋势月份");
        AdminRequestValidator.validateDateRange(startDate, endDate, "站点营收");
        AdminRequestValidator.validateDate(usageDate, "分时统计日期");
        return ApiResult.ok(financeService.getOperationsSnapshot(dailyDate, month, startDate, endDate, usageDate));
    }
}

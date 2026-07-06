package com.evcharging.app.domain.dto;

import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

/**
 * 财务报表 DTO
 */
@Data
public class FinanceReportDTO {

    /**
     * 日报表
     */
    @Data
    public static class DailyReport {
        private String date;                    // 日期 "2026-06-15"
        private Integer totalOrders;            // 总订单数
        private Integer completedOrders;        // 已完成订单数
        private BigDecimal totalRevenue;        // 总营收
        private BigDecimal electricityFee;      // 电费收入
        private BigDecimal serviceFee;          // 服务费收入
        private BigDecimal totalEnergy;         // 总电量 (kWh)
        private BigDecimal avgOrderFee;         // 平均订单金额
    }

    /**
     * 月报表
     */
    @Data
    public static class MonthlyReport {
        private String month;                   // 月份 "2026-06"
        private Integer totalOrders;
        private Integer completedOrders;
        private BigDecimal totalRevenue;
        private BigDecimal electricityFee;
        private BigDecimal serviceFee;
        private BigDecimal totalEnergy;
        private BigDecimal avgOrderFee;
        private List<DailyTrend> dailyTrends;   // 每日趋势
    }

    /**
     * 站点营收对比
     */
    @Data
    public static class StationRevenue {
        private String stationId;
        private String stationName;
        private Integer totalOrders;
        private BigDecimal totalRevenue;
        private BigDecimal avgOrderFee;
        private BigDecimal totalEnergy;
    }

    /**
     * 每日趋势数据点
     */
    @Data
    public static class DailyTrend {
        private String date;
        private BigDecimal revenue;
        private Integer orders;
    }

    /**
     * Hourly utilization and charging volume.
     */
    @Data
    public static class HourlyUsage {
        private Integer hour;
        private Integer orders;
        private BigDecimal totalEnergy;
        private BigDecimal revenue;
        private BigDecimal utilizationRate;
    }
}

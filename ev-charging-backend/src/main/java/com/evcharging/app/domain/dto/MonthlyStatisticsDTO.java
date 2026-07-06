package com.evcharging.app.domain.dto;

import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

/**
 * 月度统计数据传输对象
 */
@Data
public class MonthlyStatisticsDTO {
    
    /** 月份 (格式: YYYY-MM) */
    private String month;
    
    /** 总订单数 */
    private Integer totalOrders;
    
    /** 总充电量 (kWh) */
    private BigDecimal totalKwh;
    
    /** 总电费 */
    private BigDecimal totalElectricityFee;
    
    /** 总服务费 */
    private BigDecimal totalServiceFee;
    
    /** 总费用 */
    private BigDecimal totalFee;
    
    /** 总碳减排量 (kg) */
    private BigDecimal totalCarbonReduction;
    
    /** 平均单次充电量 */
    private BigDecimal avgKwhPerOrder;
    
    /** 平均单次费用 */
    private BigDecimal avgFeePerOrder;
    
    /** 每日明细列表 */
    private List<DailyBreakdown> dailyBreakdown;
    
    /**
     * 日明细
     */
    @Data
    public static class DailyBreakdown {
        /** 日期 (格式: YYYY-MM-DD) */
        private String date;
        
        /** 当日订单数 */
        private Integer orderCount;
        
        /** 当日充电量 */
        private BigDecimal kwh;
        
        /** 当日费用 */
        private BigDecimal fee;
        
        /** 当日碳减排 */
        private BigDecimal carbonReduction;
    }
}

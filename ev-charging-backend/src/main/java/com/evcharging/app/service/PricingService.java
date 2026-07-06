package com.evcharging.app.service;

import com.evcharging.app.domain.entity.PricingRule;
import com.evcharging.app.repository.PricingRuleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class PricingService {

    @Autowired
    private PricingRuleRepository pricingRuleRepository;

    /** 默认峰平谷电价 (元/度) */
    private static final BigDecimal PEAK_PRICE  = new BigDecimal("1.20");
    private static final BigDecimal FLAT_PRICE  = new BigDecimal("0.85");
    private static final BigDecimal VALLEY_PRICE = new BigDecimal("0.45");

    /**
     * 分时计费核心算法:
     * 1. 将充电时段按峰/平/谷边界进行时间切片
     * 2. 按每个时间切片占总时长的比例, 分配总充电量
     * 3. 各切片分别乘以对应时段电价, 累加得到总电费
     *
     * @param stationId        站点ID
     * @param start            充电开始时间
     * @param end              充电结束时间
     * @param totalKwh         总充电量 kWh
     * @param serviceFeePerKwh 服务费单价 元/度
     * @return [电费, 服务费, 总充电量, 计费明细JSON]
     */
    public BigDecimal[] calculateFee(String stationId, LocalDateTime start, LocalDateTime end,
                                     BigDecimal totalKwh, BigDecimal serviceFeePerKwh) {
        Map<String, Object> detail = calculateFeeDetail(stationId, start, end, totalKwh, serviceFeePerKwh);
        BigDecimal[] result = {
            (BigDecimal) detail.get("electricityFee"),
            (BigDecimal) detail.get("serviceFee"),
            (BigDecimal) detail.get("totalKwh"),
            null  // detail JSON will be set separately
        };
        return result;
    }

    /**
     * 分时计费 + 返回详细拆解 (供订单存储和前端展示)
     */
    public Map<String, Object> calculateFeeDetail(String stationId, LocalDateTime start, LocalDateTime end,
                                                   BigDecimal totalKwh, BigDecimal serviceFeePerKwh) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> periods = new ArrayList<>();

        List<PricingRule> rules = pricingRuleRepository.findByStationId(stationId);

        long totalSeconds = Duration.between(start, end).getSeconds();
        if (totalSeconds <= 0) {
            result.put("electricityFee", BigDecimal.ZERO);
            result.put("serviceFee", BigDecimal.ZERO);
            result.put("totalKwh", BigDecimal.ZERO);
            result.put("periods", periods);
            return result;
        }

        // ---- 时间切片: 按小时分段, 每段归属到一个时段 ----
        Map<String, Long> periodSeconds = new LinkedHashMap<>();

        LocalDateTime cursor = start;
        while (cursor.isBefore(end)) {
            LocalDateTime segEnd = cursor.plusHours(1);
            if (segEnd.isAfter(end)) {
                segEnd = end;
            }

            long segSeconds = Duration.between(cursor, segEnd).getSeconds();
            String period = getPeriodForHour(cursor.getHour(), rules);

            periodSeconds.merge(period, segSeconds, Long::sum);
            cursor = segEnd;
        }

        // ---- 按时间比例分配电量, 分别计费 ----
        BigDecimal totalElectricityFee = BigDecimal.ZERO;

        for (Map.Entry<String, Long> entry : periodSeconds.entrySet()) {
            String period = entry.getKey();
            long seconds = entry.getValue();

            BigDecimal ratio = BigDecimal.valueOf(seconds)
                    .divide(BigDecimal.valueOf(totalSeconds), 6, RoundingMode.HALF_UP);
            BigDecimal periodKwh = totalKwh.multiply(ratio).setScale(4, RoundingMode.HALF_UP);
            BigDecimal unitPrice = getPriceForPeriod(period, rules);
            BigDecimal periodFee = periodKwh.multiply(unitPrice);

            totalElectricityFee = totalElectricityFee.add(periodFee);

            Map<String, Object> periodDetail = new LinkedHashMap<>();
            periodDetail.put("period", period);
            periodDetail.put("seconds", seconds);
            periodDetail.put("kwh", periodKwh);
            periodDetail.put("unitPrice", unitPrice);
            periodDetail.put("fee", periodFee.setScale(2, RoundingMode.HALF_UP));
            periods.add(periodDetail);
        }

        BigDecimal svcRate = serviceFeePerKwh != null ? serviceFeePerKwh : new BigDecimal("0.30");
        BigDecimal totalServiceFee = totalKwh.multiply(svcRate).setScale(2, RoundingMode.HALF_UP);

        totalElectricityFee = totalElectricityFee.setScale(2, RoundingMode.HALF_UP);
        BigDecimal finalKwh = totalKwh.setScale(2, RoundingMode.HALF_UP);

        result.put("electricityFee", totalElectricityFee);
        result.put("serviceFee", totalServiceFee);
        result.put("totalKwh", finalKwh);
        result.put("periods", periods);
        return result;
    }

    /**
     * 根据小时数确定时段名称 (峰/平/谷)
     */
    private String getPeriodForHour(int hour, List<PricingRule> rules) {
        if (rules != null && !rules.isEmpty()) {
            for (PricingRule rule : rules) {
                int s = rule.getStartHour();
                int e = rule.getEndHour();
                if (s < e) {
                    if (hour >= s && hour < e) return rule.getPeriodName();
                } else {
                    // 跨日时段 e.g. 21-08
                    if (hour >= s || hour < e) return rule.getPeriodName();
                }
            }
        }
        // 默认峰平谷规则
        if ((hour >= 8 && hour < 12) || (hour >= 17 && hour < 21)) {
            return "峰";
        } else if (hour >= 12 && hour < 17) {
            return "平";
        } else {
            return "谷";
        }
    }

    /**
     * 根据时段名称获取电价
     */
    private BigDecimal getPriceForPeriod(String periodName, List<PricingRule> rules) {
        if (rules != null && !rules.isEmpty()) {
            for (PricingRule rule : rules) {
                if (rule.getPeriodName().equals(periodName)) {
                    return rule.getPricePerKwh();
                }
            }
        }
        // 默认价格
        return switch (periodName) {
            case "峰" -> PEAK_PRICE;
            case "平" -> FLAT_PRICE;
            case "谷" -> VALLEY_PRICE;
            default -> FLAT_PRICE;
        };
    }

    /**
     * 获取某小时的时段名称 (用于前端展示当前时段)
     */
    public String getPeriodName(int hour) {
        if ((hour >= 8 && hour < 12) || (hour >= 17 && hour < 21)) {
            return "峰";
        } else if (hour >= 12 && hour < 17) {
            return "平";
        } else {
            return "谷";
        }
    }

    /**
     * 获取某小时的单价 (用于前端展示)
     */
    public BigDecimal getPriceForHour(int hour, List<PricingRule> rules) {
        String period = getPeriodForHour(hour, rules);
        return getPriceForPeriod(period, rules);
    }
}

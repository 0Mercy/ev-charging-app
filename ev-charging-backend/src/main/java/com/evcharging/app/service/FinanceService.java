package com.evcharging.app.service;

import com.evcharging.app.domain.dto.FinanceReportDTO;
import com.evcharging.app.domain.entity.ChargingOrder;
import com.evcharging.app.repository.ChargingOrderRepository;
import com.evcharging.app.repository.ChargingStationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class FinanceService {

    @Autowired
    private ChargingOrderRepository orderRepository;

    @Autowired
    private ChargingStationRepository stationRepository;

    /**
     * 生成日报表
     */
    public FinanceReportDTO.DailyReport getDailyReport(String date) {
        LocalDate localDate = LocalDate.parse(date);
        LocalDateTime startOfDay = localDate.atStartOfDay();
        LocalDateTime endOfDay = localDate.plusDays(1).atStartOfDay();

        List<ChargingOrder> orders = orderRepository.findByStartTimeBetween(startOfDay, endOfDay);

        return calculateReport(orders, date);
    }

    /**
     * 生成月报表
     */
    public FinanceReportDTO.MonthlyReport getMonthlyReport(String month) {
        // month format: "2026-06"
        LocalDate firstDayOfMonth = LocalDate.parse(month + "-01");
        LocalDate firstDayOfNextMonth = firstDayOfMonth.plusMonths(1);

        LocalDateTime start = firstDayOfMonth.atStartOfDay();
        LocalDateTime end = firstDayOfNextMonth.atStartOfDay();

        List<ChargingOrder> orders = orderRepository.findByStartTimeBetween(start, end);

        FinanceReportDTO.MonthlyReport report = new FinanceReportDTO.MonthlyReport();
        report.setMonth(month);

        // 总体统计
        int totalOrders = orders.size();
        int completedOrders = (int) orders.stream().filter(o -> o.getStatus() == 2).count();

        BigDecimal totalRevenue = orders.stream()
                .filter(o -> o.getStatus() == 2)
                .map(o -> o.getTotalFee() != null ? o.getTotalFee() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal electricityFee = orders.stream()
                .filter(o -> o.getStatus() == 2)
                .map(o -> o.getElectricityFee() != null ? o.getElectricityFee() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal serviceFee = orders.stream()
                .filter(o -> o.getStatus() == 2)
                .map(o -> o.getServiceFee() != null ? o.getServiceFee() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalEnergy = orders.stream()
                .filter(o -> o.getStatus() == 2)
                .map(o -> o.getTotalElectricity() != null ? o.getTotalElectricity() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal avgOrderFee = completedOrders > 0
                ? totalRevenue.divide(BigDecimal.valueOf(completedOrders), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        report.setTotalOrders(totalOrders);
        report.setCompletedOrders(completedOrders);
        report.setTotalRevenue(totalRevenue);
        report.setElectricityFee(electricityFee);
        report.setServiceFee(serviceFee);
        report.setTotalEnergy(totalEnergy);
        report.setAvgOrderFee(avgOrderFee);

        // 每日趋势
        Map<String, List<ChargingOrder>> dailyGroups = orders.stream()
                .filter(o -> o.getStatus() == 2)
                .collect(Collectors.groupingBy(o ->
                        o.getStartTime().toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
                ));

        List<FinanceReportDTO.DailyTrend> trends = dailyGroups.entrySet().stream()
                .map(entry -> {
                    FinanceReportDTO.DailyTrend trend = new FinanceReportDTO.DailyTrend();
                    trend.setDate(entry.getKey());
                    trend.setOrders(entry.getValue().size());
                    BigDecimal dayRevenue = entry.getValue().stream()
                            .map(o -> o.getTotalFee() != null ? o.getTotalFee() : BigDecimal.ZERO)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    trend.setRevenue(dayRevenue);
                    return trend;
                })
                .sorted(Comparator.comparing(FinanceReportDTO.DailyTrend::getDate))
                .collect(Collectors.toList());

        report.setDailyTrends(trends);

        return report;
    }

    /**
     * 站点营收对比
     */
    public List<FinanceReportDTO.StationRevenue> getStationRevenue(String startDate, String endDate) {
        LocalDateTime start = LocalDate.parse(startDate).atStartOfDay();
        LocalDateTime end = LocalDate.parse(endDate).plusDays(1).atStartOfDay();

        List<ChargingOrder> orders = orderRepository.findByStartTimeBetween(start, end);

        Map<String, List<ChargingOrder>> stationGroups = orders.stream()
                .filter(o -> o.getStatus() == 2)
                .collect(Collectors.groupingBy(ChargingOrder::getStationId));

        return stationGroups.entrySet().stream()
                .map(entry -> {
                    String stationId = entry.getKey();
                    List<ChargingOrder> stationOrders = entry.getValue();

                    FinanceReportDTO.StationRevenue revenue = new FinanceReportDTO.StationRevenue();
                    revenue.setStationId(stationId);
                    revenue.setStationName(
                            stationRepository.findById(stationId)
                                    .map(s -> s.getName())
                                    .orElse("未知站点")
                    );
                    revenue.setTotalOrders(stationOrders.size());

                    BigDecimal totalRev = stationOrders.stream()
                            .map(o -> o.getTotalFee() != null ? o.getTotalFee() : BigDecimal.ZERO)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    revenue.setTotalRevenue(totalRev);

                    BigDecimal avgFee = stationOrders.size() > 0
                            ? totalRev.divide(BigDecimal.valueOf(stationOrders.size()), 2, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO;
                    revenue.setAvgOrderFee(avgFee);

                    BigDecimal totalEnergy = stationOrders.stream()
                            .map(o -> o.getTotalElectricity() != null ? o.getTotalElectricity() : BigDecimal.ZERO)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    revenue.setTotalEnergy(totalEnergy);

                    return revenue;
                })
                .sorted(Comparator.comparing(FinanceReportDTO.StationRevenue::getTotalRevenue).reversed())
                .collect(Collectors.toList());
    }

    /**
     * Hourly charging volume, revenue and rough utilization for a day.
     */
    public List<FinanceReportDTO.HourlyUsage> getHourlyUsage(String date) {
        LocalDate localDate = LocalDate.parse(date);
        LocalDateTime start = localDate.atStartOfDay();
        LocalDateTime end = localDate.plusDays(1).atStartOfDay();

        List<ChargingOrder> orders = orderRepository.findByStartTimeBetween(start, end).stream()
                .filter(o -> o.getStatus() == 2)
                .collect(Collectors.toList());

        long pileCount = Math.max(1L, stationRepository.findAll().stream()
                .mapToLong(s -> s.getTotalPiles() == null ? 0 : s.getTotalPiles())
                .sum());

        Map<Integer, List<ChargingOrder>> hourlyGroups = orders.stream()
                .filter(o -> o.getStartTime() != null)
                .collect(Collectors.groupingBy(o -> o.getStartTime().getHour()));

        List<FinanceReportDTO.HourlyUsage> result = new ArrayList<>();
        for (int hour = 0; hour < 24; hour++) {
            List<ChargingOrder> hourlyOrders = hourlyGroups.getOrDefault(hour, Collections.emptyList());
            BigDecimal revenue = hourlyOrders.stream()
                    .map(o -> o.getTotalFee() != null ? o.getTotalFee() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal energy = hourlyOrders.stream()
                    .map(o -> o.getTotalElectricity() != null ? o.getTotalElectricity() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            FinanceReportDTO.HourlyUsage usage = new FinanceReportDTO.HourlyUsage();
            usage.setHour(hour);
            usage.setOrders(hourlyOrders.size());
            usage.setRevenue(revenue);
            usage.setTotalEnergy(energy);
            usage.setUtilizationRate(BigDecimal.valueOf(hourlyOrders.size())
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(pileCount), 2, RoundingMode.HALF_UP));
            result.add(usage);
        }
        return result;
    }

    /**
     * 通用报表计算
     */
    private FinanceReportDTO.DailyReport calculateReport(List<ChargingOrder> orders, String date) {
        FinanceReportDTO.DailyReport report = new FinanceReportDTO.DailyReport();
        report.setDate(date);

        int totalOrders = orders.size();
        int completedOrders = (int) orders.stream().filter(o -> o.getStatus() == 2).count();

        BigDecimal totalRevenue = orders.stream()
                .filter(o -> o.getStatus() == 2)
                .map(o -> o.getTotalFee() != null ? o.getTotalFee() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal electricityFee = orders.stream()
                .filter(o -> o.getStatus() == 2)
                .map(o -> o.getElectricityFee() != null ? o.getElectricityFee() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal serviceFee = orders.stream()
                .filter(o -> o.getStatus() == 2)
                .map(o -> o.getServiceFee() != null ? o.getServiceFee() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalEnergy = orders.stream()
                .filter(o -> o.getStatus() == 2)
                .map(o -> o.getTotalElectricity() != null ? o.getTotalElectricity() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal avgOrderFee = completedOrders > 0
                ? totalRevenue.divide(BigDecimal.valueOf(completedOrders), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        report.setTotalOrders(totalOrders);
        report.setCompletedOrders(completedOrders);
        report.setTotalRevenue(totalRevenue);
        report.setElectricityFee(electricityFee);
        report.setServiceFee(serviceFee);
        report.setTotalEnergy(totalEnergy);
        report.setAvgOrderFee(avgOrderFee);

        return report;
    }
}

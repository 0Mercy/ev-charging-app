package com.evcharging.app.service;

import com.evcharging.app.domain.entity.ChargingOrder;
import com.evcharging.app.domain.entity.ChargingPile;
import com.evcharging.app.domain.entity.ChargingStation;
import com.evcharging.app.repository.ChargingOrderRepository;
import com.evcharging.app.repository.ChargingPileRepository;
import com.evcharging.app.repository.ChargingStationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class ChargingService {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ChargingOrderRepository orderRepository;

    @Autowired
    private ChargingPileRepository pileRepository;

    @Autowired
    private ChargingStationRepository stationRepository;

    @Autowired
    private PricingService pricingService;

    @Autowired
    private UserService userService;

    @Autowired
    private MqttCommandService mqttCommandService;

    @Autowired
    private NotificationService notificationService;

    /**
     * 启动充电: Redis分布式锁 -> 校验桩状态 -> 创建订单 -> 更新桩状态 -> MQTT下发启动指令
     */
    @Transactional
    public ChargingOrder startCharging(String pileId, Long userId) {
        String lockKey = "lock:pile:" + pileId;
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(lockKey, "LOCKED", 2, TimeUnit.HOURS);
        if (Boolean.FALSE.equals(locked)) {
            throw new RuntimeException("该充电桩正在使用中或已被锁定");
        }

        try {
            ChargingPile pile = pileRepository.findById(pileId)
                    .orElseThrow(() -> new RuntimeException("充电桩不存在: " + pileId));
            if (pile.getStatus() != 0) {
                throw new RuntimeException("充电桩当前不可用 (状态: " + pile.getStatus() + ")");
            }

            // 更新桩状态为充电中
            pile.setStatus(1);
            pileRepository.save(pile);

            // 创建订单
            ChargingOrder order = new ChargingOrder();
            order.setOrderId("ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
            order.setUserId(userId);
            order.setPileId(pileId);
            order.setStationId(pile.getStationId());
            order.setStartTime(LocalDateTime.now());
            order.setStatus(0); // 进行中

            // 记录充电开始时的电表读数
            if (pile.getAccumulatedEnergy() != null) {
                order.setStartElectricity(pile.getAccumulatedEnergy());
            }

            orderRepository.save(order);

            // 通过 MQTT 向充电桩下发启动指令
            mqttCommandService.sendCommand(pileId, "start");

            return order;
        } catch (Exception e) {
            redisTemplate.delete(lockKey);
            throw e;
        }
    }

    /**
     * 停止充电: 结算费用(峰平谷分时计价) -> 更新订单 -> 释放桩 -> MQTT下发停止指令
     */
    @Transactional
    public ChargingOrder stopCharging(String orderId) {
        return stopCharging(orderId, null);
    }

    @Transactional
    public ChargingOrder stopCharging(String orderId, Long userId) {
        ChargingOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("订单不存在: " + orderId));

        assertOrderOwner(order, userId);

        if (order.getStatus() != 0) {
            throw new RuntimeException("订单不在充电中");
        }

        order.setEndTime(LocalDateTime.now());
        order.setStatus(1); // 待支付

        // 获取充电桩信息
        ChargingPile pile = pileRepository.findById(order.getPileId()).orElse(null);

        // 记录充电结束时的电表读数
        if (pile != null && pile.getAccumulatedEnergy() != null) {
            order.setEndElectricity(pile.getAccumulatedEnergy());
        }

        // 计算总充电量: 优先使用电表读数差值, 否则用功率×时长估算
        BigDecimal totalKwh;
        if (order.getStartElectricity() != null && order.getEndElectricity() != null) {
            totalKwh = order.getEndElectricity().subtract(order.getStartElectricity());
            if (totalKwh.compareTo(BigDecimal.ZERO) <= 0) {
                // 电表读数异常(比如模拟器重置了), 回退到功率估算
                totalKwh = null;
            }
        } else {
            totalKwh = null;
        }

        if (totalKwh == null) {
            // 回退: 用额定功率×时长估算
            BigDecimal powerKw = new BigDecimal("60");
            if (pile != null && pile.getPowerRating() != null) {
                powerKw = pile.getPowerRating();
            }
            long seconds = java.time.Duration.between(order.getStartTime(), order.getEndTime()).getSeconds();
            BigDecimal hours = BigDecimal.valueOf(seconds)
                    .divide(BigDecimal.valueOf(3600), 6, java.math.RoundingMode.HALF_UP);
            totalKwh = powerKw.multiply(hours).setScale(2, java.math.RoundingMode.HALF_UP);
        }

        // 获取站点服务费
        BigDecimal serviceFeeRate = new BigDecimal("0.30");
        if (order.getStationId() != null) {
            ChargingStation station = stationRepository.findById(order.getStationId()).orElse(null);
            if (station != null && station.getServiceFee() != null) {
                serviceFeeRate = station.getServiceFee();
            }
        }

        // 峰平谷分时计费 + 获取详细拆解
        Map<String, Object> feeDetail = pricingService.calculateFeeDetail(
                order.getStationId(), order.getStartTime(), order.getEndTime(),
                totalKwh, serviceFeeRate);

        BigDecimal elecFee = (BigDecimal) feeDetail.get("electricityFee");
        BigDecimal svcFee = (BigDecimal) feeDetail.get("serviceFee");
        BigDecimal totalKwhResult = (BigDecimal) feeDetail.get("totalKwh");

        order.setTotalElectricity(totalKwhResult);
        order.setElectricityFee(elecFee);
        order.setServiceFee(svcFee);
        order.setTotalFee(elecFee.add(svcFee));

        // 存储分时计费明细 JSON (供前端展示峰平谷拆解)
        try {
            order.setBillingDetail(new com.fasterxml.jackson.databind.ObjectMapper()
                    .writeValueAsString(feeDetail));
        } catch (Exception e) {
            order.setBillingDetail("{}");
        }

        // 碳减排估算: 每度电约减排0.5kg CO2 (相比燃油车)
        order.setCarbonEmission(totalKwh.multiply(new BigDecimal("0.50"))
                .setScale(2, java.math.RoundingMode.HALF_UP));

        orderRepository.save(order);

        // 释放桩
        if (pile != null) {
            pile.setStatus(0);
            pileRepository.save(pile);
        }

        // 释放Redis锁
        redisTemplate.delete("lock:pile:" + order.getPileId());

        // MQTT下发停止指令
        mqttCommandService.sendCommand(order.getPileId(), "stop");

        // 推送充电完成通知
        try {
            notificationService.notifyChargingComplete(order);
        } catch (Exception e) {
            // 推送失败不影响主流程
            System.err.println("[通知] 充电完成通知发送失败: " + e.getMessage());
        }

        return order;
    }

    /**
     * 支付订单: 扣减用户余额, 更新订单状态为已完成
     */
    @Transactional
    public ChargingOrder payOrder(String orderId) {
        return payOrder(orderId, null);
    }

    @Transactional
    public ChargingOrder payOrder(String orderId, Long userId) {
        ChargingOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("订单不存在: " + orderId));

        assertOrderOwner(order, userId);

        if (order.getStatus() != 1) {
            throw new RuntimeException("订单不在待支付状态");
        }

        // 扣减余额
        userService.deductBalance(order.getUserId(), order.getTotalFee());

        order.setStatus(2); // 已完成
        order.setPayTime(LocalDateTime.now());
        return orderRepository.save(order);
    }

    /**
     * 获取用户的历史订单
     */
    public List<ChargingOrder> getUserOrders(Long userId) {
        return orderRepository.findByUserIdOrderByStartTimeDesc(userId);
    }

    /**
     * 获取订单详情
     */
    public ChargingOrder getOrder(String orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("订单不存在: " + orderId));
    }

    public ChargingOrder getOrderForUser(String orderId, Long userId) {
        ChargingOrder order = getOrder(orderId);
        assertOrderOwner(order, userId);
        return order;
    }

    /**
     * 管理端异常订单处理：仅允许取消进行中或待支付订单。
     * 进行中订单取消时同步释放充电桩和 Redis 锁，已完成订单不能回退。
     */
    @Transactional
    public ChargingOrder cancelAbnormalOrder(String orderId) {
        ChargingOrder order = getOrder(orderId);
        if (order.getStatus() != 0 && order.getStatus() != 1) {
            throw new IllegalArgumentException("仅进行中或待支付订单可以取消");
        }

        boolean charging = order.getStatus() == 0;
        if (charging) {
            order.setEndTime(LocalDateTime.now());
        }
        order.setStatus(3);
        ChargingOrder saved = orderRepository.save(order);

        if (charging) {
            pileRepository.findById(order.getPileId()).ifPresent(pile -> {
                if (pile.getStatus() == 1) {
                    pile.setStatus(0);
                    pileRepository.save(pile);
                }
            });
            redisTemplate.delete("lock:pile:" + order.getPileId());
            try {
                mqttCommandService.sendCommand(order.getPileId(), "stop");
            } catch (Exception e) {
                System.err.println("[订单管理] 取消订单后停止指令下发失败: " + e.getMessage());
            }
        }

        return saved;
    }

    private void assertOrderOwner(ChargingOrder order, Long userId) {
        if (userId != null && !userId.equals(order.getUserId())) {
            throw new RuntimeException("无权操作该订单");
        }
    }

    /**
     * 获取用户的月度统计数据
     */
    public com.evcharging.app.domain.dto.MonthlyStatisticsDTO getMonthlyStatistics(Long userId, String month) {
        // 解析月份参数 (格式: YYYY-MM)
        java.time.YearMonth yearMonth;
        try {
            yearMonth = java.time.YearMonth.parse(month);
        } catch (Exception e) {
            throw new RuntimeException("月份格式错误，应为 YYYY-MM");
        }

        LocalDateTime startDate = yearMonth.atDay(1).atStartOfDay();
        LocalDateTime endDate = yearMonth.plusMonths(1).atDay(1).atStartOfDay();

        // 查询该月所有已完成的订单
        List<ChargingOrder> orders = orderRepository.findCompletedOrdersByUserAndMonth(
            userId, startDate, endDate
        );

        // 计算总数据
        com.evcharging.app.domain.dto.MonthlyStatisticsDTO stats = 
            new com.evcharging.app.domain.dto.MonthlyStatisticsDTO();
        stats.setMonth(month);
        stats.setTotalOrders(orders.size());

        if (orders.isEmpty()) {
            stats.setTotalKwh(BigDecimal.ZERO);
            stats.setTotalElectricityFee(BigDecimal.ZERO);
            stats.setTotalServiceFee(BigDecimal.ZERO);
            stats.setTotalFee(BigDecimal.ZERO);
            stats.setTotalCarbonReduction(BigDecimal.ZERO);
            stats.setAvgKwhPerOrder(BigDecimal.ZERO);
            stats.setAvgFeePerOrder(BigDecimal.ZERO);
            stats.setDailyBreakdown(new java.util.ArrayList<>());
            return stats;
        }

        BigDecimal totalKwh = BigDecimal.ZERO;
        BigDecimal totalElecFee = BigDecimal.ZERO;
        BigDecimal totalSvcFee = BigDecimal.ZERO;
        BigDecimal totalFee = BigDecimal.ZERO;
        BigDecimal totalCarbon = BigDecimal.ZERO;

        // 按日期分组的Map
        java.util.Map<String, com.evcharging.app.domain.dto.MonthlyStatisticsDTO.DailyBreakdown> dailyMap = 
            new java.util.LinkedHashMap<>();

        for (ChargingOrder order : orders) {
            // 累计总数据
            if (order.getTotalElectricity() != null) {
                totalKwh = totalKwh.add(order.getTotalElectricity());
            }
            if (order.getElectricityFee() != null) {
                totalElecFee = totalElecFee.add(order.getElectricityFee());
            }
            if (order.getServiceFee() != null) {
                totalSvcFee = totalSvcFee.add(order.getServiceFee());
            }
            if (order.getTotalFee() != null) {
                totalFee = totalFee.add(order.getTotalFee());
            }
            if (order.getCarbonEmission() != null) {
                totalCarbon = totalCarbon.add(order.getCarbonEmission());
            }

            // 按日期分组
            String dateKey = order.getStartTime().toLocalDate().toString();
            com.evcharging.app.domain.dto.MonthlyStatisticsDTO.DailyBreakdown daily = 
                dailyMap.computeIfAbsent(dateKey, k -> {
                    com.evcharging.app.domain.dto.MonthlyStatisticsDTO.DailyBreakdown d = 
                        new com.evcharging.app.domain.dto.MonthlyStatisticsDTO.DailyBreakdown();
                    d.setDate(dateKey);
                    d.setOrderCount(0);
                    d.setKwh(BigDecimal.ZERO);
                    d.setFee(BigDecimal.ZERO);
                    d.setCarbonReduction(BigDecimal.ZERO);
                    return d;
                });

            daily.setOrderCount(daily.getOrderCount() + 1);
            if (order.getTotalElectricity() != null) {
                daily.setKwh(daily.getKwh().add(order.getTotalElectricity()));
            }
            if (order.getTotalFee() != null) {
                daily.setFee(daily.getFee().add(order.getTotalFee()));
            }
            if (order.getCarbonEmission() != null) {
                daily.setCarbonReduction(daily.getCarbonReduction().add(order.getCarbonEmission()));
            }
        }

        stats.setTotalKwh(totalKwh.setScale(2, java.math.RoundingMode.HALF_UP));
        stats.setTotalElectricityFee(totalElecFee.setScale(2, java.math.RoundingMode.HALF_UP));
        stats.setTotalServiceFee(totalSvcFee.setScale(2, java.math.RoundingMode.HALF_UP));
        stats.setTotalFee(totalFee.setScale(2, java.math.RoundingMode.HALF_UP));
        stats.setTotalCarbonReduction(totalCarbon.setScale(2, java.math.RoundingMode.HALF_UP));

        // 计算平均值
        BigDecimal orderCount = new BigDecimal(orders.size());
        stats.setAvgKwhPerOrder(totalKwh.divide(orderCount, 2, java.math.RoundingMode.HALF_UP));
        stats.setAvgFeePerOrder(totalFee.divide(orderCount, 2, java.math.RoundingMode.HALF_UP));

        // 转换日明细为列表
        stats.setDailyBreakdown(new java.util.ArrayList<>(dailyMap.values()));

        return stats;
    }
}

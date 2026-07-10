package com.evcharging.app.repository;

import com.evcharging.app.domain.entity.ChargingOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ChargingOrderRepository extends JpaRepository<ChargingOrder, String>, JpaSpecificationExecutor<ChargingOrder> {
    List<ChargingOrder> findByPileIdAndStatus(String pileId, Integer status);
    List<ChargingOrder> findByUserIdOrderByStartTimeDesc(Long userId);
    List<ChargingOrder> findByStatus(Integer status);

    @Query("SELECT COUNT(o) FROM ChargingOrder o WHERE o.startTime >= :start AND o.startTime < :end")
    long countByDateRange(LocalDateTime start, LocalDateTime end);

    @Query("SELECT COALESCE(SUM(o.totalFee), 0) FROM ChargingOrder o WHERE o.status = 2 AND o.startTime >= :start AND o.startTime < :end")
    BigDecimal sumRevenueByDateRange(LocalDateTime start, LocalDateTime end);

    /**
     * 按用户ID和时间范围查询订单（用于月度统计）
     * 状态 2=已完成，只统计已完成的订单
     */
    @Query("SELECT o FROM ChargingOrder o WHERE o.userId = :userId AND o.status = 2 " +
           "AND o.startTime >= :startDate AND o.startTime < :endDate " +
           "ORDER BY o.startTime ASC")
    List<ChargingOrder> findCompletedOrdersByUserAndMonth(Long userId, LocalDateTime startDate, LocalDateTime endDate);

    /**
     * 按时间范围查询所有订单（用于财务报表）
     */
    List<ChargingOrder> findByStartTimeBetween(LocalDateTime start, LocalDateTime end);
}

package com.evcharging.app.repository;

import com.evcharging.app.domain.entity.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    List<Reservation> findByUserIdOrderByCreateTimeDesc(Long userId);

    List<Reservation> findByPileIdAndStatus(String pileId, Integer status);

    /** 检查某充电桩在指定时间段内是否有冲突的预约 */
    @Query("SELECT COUNT(r) FROM Reservation r WHERE r.pileId = :pileId AND r.status IN (0) " +
           "AND r.reserveStart < :endTime AND r.reserveEnd > :startTime")
    long countConflicts(String pileId, LocalDateTime startTime, LocalDateTime endTime);

    /** 查找所有已过期但未处理的预约 */
    @Query("SELECT r FROM Reservation r WHERE r.status = 0 AND r.reserveEnd < :now")
    List<Reservation> findExpiredReservations(LocalDateTime now);
}

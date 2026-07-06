package com.evcharging.app.service;

import com.evcharging.app.domain.entity.ChargingPile;
import com.evcharging.app.domain.entity.Reservation;
import com.evcharging.app.repository.ChargingPileRepository;
import com.evcharging.app.repository.ReservationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ReservationService {

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private ChargingPileRepository pileRepository;

    /**
     * 创建预约: 校验桩状态 + 时间不冲突
     */
    @Transactional
    public Reservation createReservation(Long userId, String pileId, String stationId,
                                         LocalDateTime start, LocalDateTime end, String remark) {
        // 校验充电桩存在且空闲
        ChargingPile pile = pileRepository.findById(pileId)
                .orElseThrow(() -> new RuntimeException("充电桩不存在: " + pileId));
        if (pile.getStatus() != 0) {
            throw new RuntimeException("充电桩当前不可预约 (状态: " + pile.getStatus() + ")");
        }

        // 校验时间范围 (至少10分钟后, 最多提前7天)
        LocalDateTime now = LocalDateTime.now();
        if (start.isBefore(now.plusMinutes(10))) {
            throw new RuntimeException("预约时间需在10分钟之后");
        }
        if (start.isAfter(now.plusDays(7))) {
            throw new RuntimeException("预约时间不能超过7天");
        }
        if (end.isBefore(start) || end.equals(start)) {
            throw new RuntimeException("预约结束时间必须晚于开始时间");
        }
        if (java.time.Duration.between(start, end).toHours() > 4) {
            throw new RuntimeException("单次预约最长4小时");
        }

        // 校验时间冲突
        long conflicts = reservationRepository.countConflicts(pileId, start, end);
        if (conflicts > 0) {
            throw new RuntimeException("该时间段已被其他人预约");
        }

        Reservation r = new Reservation();
        r.setUserId(userId);
        r.setPileId(pileId);
        r.setStationId(stationId);
        r.setReserveStart(start);
        r.setReserveEnd(end);
        r.setStatus(0);
        r.setRemark(remark);
        return reservationRepository.save(r);
    }

    /**
     * 取消预约
     */
    @Transactional
    public Reservation cancelReservation(Long reservationId, Long userId) {
        Reservation r = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new RuntimeException("预约不存在"));
        if (!r.getUserId().equals(userId)) {
            throw new RuntimeException("无权操作此预约");
        }
        if (r.getStatus() != 0) {
            throw new RuntimeException("预约状态不允许取消 (当前: " + r.getStatus() + ")");
        }
        r.setStatus(2);
        r.setCancelTime(LocalDateTime.now());
        return reservationRepository.save(r);
    }

    /**
     * 获取用户的所有预约
     */
    public List<Reservation> getUserReservations(Long userId) {
        return reservationRepository.findByUserIdOrderByCreateTimeDesc(userId);
    }

    /**
     * 定时任务: 每5分钟检查过期预约并自动标记
     */
    @Scheduled(fixedRate = 300000)
    @Transactional
    public void expireOverdueReservations() {
        List<Reservation> expired = reservationRepository.findExpiredReservations(LocalDateTime.now());
        for (Reservation r : expired) {
            r.setStatus(3); // 已过期
            reservationRepository.save(r);
        }
        if (!expired.isEmpty()) {
            System.out.println("[Reservation] Expired " + expired.size() + " reservations.");
        }
    }
}

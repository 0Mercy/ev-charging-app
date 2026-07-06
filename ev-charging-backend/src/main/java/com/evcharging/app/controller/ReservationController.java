package com.evcharging.app.controller;

import com.evcharging.app.config.AuthContext;
import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.entity.Reservation;
import com.evcharging.app.service.ReservationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reserve")
public class ReservationController {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping
    public ApiResult<Reservation> create(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        try {
            Long userId = AuthContext.currentUserId(request);
            String pileId = (String) body.get("pileId");
            String stationId = (String) body.get("stationId");
            String remark = (String) body.get("remark");
            LocalDateTime start = LocalDateTime.parse((String) body.get("reserveStart"), DATE_TIME_FORMATTER);
            LocalDateTime end = LocalDateTime.parse((String) body.get("reserveEnd"), DATE_TIME_FORMATTER);
            return ApiResult.ok(reservationService.createReservation(userId, pileId, stationId, start, end, remark));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @GetMapping("/list")
    public ApiResult<List<Reservation>> list(HttpServletRequest request) {
        Long userId = AuthContext.currentUserId(request);
        return ApiResult.ok(reservationService.getUserReservations(userId));
    }

    @PostMapping("/{id}/cancel")
    public ApiResult<Reservation> cancel(@PathVariable Long id, HttpServletRequest request) {
        try {
            Long userId = AuthContext.currentUserId(request);
            return ApiResult.ok(reservationService.cancelReservation(id, userId));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }
}

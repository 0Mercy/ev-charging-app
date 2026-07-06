package com.evcharging.app.controller;

import com.evcharging.app.config.AuthContext;
import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.entity.ChargingOrder;
import com.evcharging.app.domain.entity.ChargingPile;
import com.evcharging.app.repository.ChargingPileRepository;
import com.evcharging.app.service.ChargingService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/charge")
public class ChargingController {

    private final ChargingService chargingService;
    private final ChargingPileRepository pileRepository;

    public ChargingController(ChargingService chargingService, ChargingPileRepository pileRepository) {
        this.chargingService = chargingService;
        this.pileRepository = pileRepository;
    }

    @GetMapping("/piles")
    public ApiResult<List<ChargingPile>> listPiles(@RequestParam(required = false) Integer status) {
        List<ChargingPile> piles = status != null ? pileRepository.findByStatus(status) : pileRepository.findAll();
        return ApiResult.ok(piles);
    }

    @GetMapping("/pile/{pileId}")
    public ApiResult<ChargingPile> getPile(@PathVariable String pileId) {
        return pileRepository.findById(pileId)
                .map(ApiResult::ok)
                .orElse(ApiResult.fail("充电桩不存在"));
    }

    @PostMapping("/start")
    public ApiResult<ChargingOrder> startCharging(@RequestBody Map<String, Object> request,
                                                   HttpServletRequest httpRequest) {
        String pileId = (String) request.get("pileId");
        Long userId = AuthContext.currentUserId(httpRequest);
        try {
            return ApiResult.ok(chargingService.startCharging(pileId, userId));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @PostMapping("/stop")
    public ApiResult<ChargingOrder> stopCharging(@RequestBody Map<String, String> request,
                                                  HttpServletRequest httpRequest) {
        String orderId = request.get("orderId");
        Long userId = AuthContext.currentUserId(httpRequest);
        try {
            return ApiResult.ok(chargingService.stopCharging(orderId, userId));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }
}

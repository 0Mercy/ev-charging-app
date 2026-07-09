package com.evcharging.app.controller;

import com.evcharging.app.config.AdminAuthContext;
import com.evcharging.app.config.AdminRoleGuard;
import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.dto.AdminProfile;
import com.evcharging.app.domain.entity.ChargingPile;
import com.evcharging.app.repository.ChargingPileRepository;
import com.evcharging.app.service.AdminAuditService;
import com.evcharging.app.service.MqttCommandService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/pile-control")
public class PileControlController {

    private final MqttCommandService mqttCommandService;
    private final ChargingPileRepository pileRepository;
    private final AdminAuditService adminAuditService;

    public PileControlController(MqttCommandService mqttCommandService,
                                 ChargingPileRepository pileRepository,
                                 AdminAuditService adminAuditService) {
        this.mqttCommandService = mqttCommandService;
        this.pileRepository = pileRepository;
        this.adminAuditService = adminAuditService;
    }

    @PostMapping("/{pileId}/reboot")
    public ApiResult<String> rebootPile(@PathVariable String pileId, HttpServletRequest request) {
        try {
            AdminProfile admin = AdminAuthContext.currentAdmin(request);
            AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS");
            if (!pileRepository.existsById(pileId)) {
                return ApiResult.fail("充电桩不存在");
            }
            mqttCommandService.rebootPile(pileId);
            adminAuditService.log(
                    admin,
                    "REBOOT_PILE",
                    "PILE",
                    pileId,
                    Map.of("action", "reboot"),
                    request.getRemoteAddr()
            );
            return ApiResult.ok("重启指令已下发");
        } catch (Exception e) {
            return ApiResult.fail("指令下发失败: " + e.getMessage());
        }
    }

    @PostMapping("/{pileId}/firmware-update")
    public ApiResult<String> updateFirmware(@PathVariable String pileId,
                                            @RequestBody Map<String, String> requestBody,
                                            HttpServletRequest request) {
        try {
            AdminProfile admin = AdminAuthContext.currentAdmin(request);
            AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS");
            String version = requestBody.get("version");
            String url = requestBody.get("url");
            if (version == null || url == null) {
                return ApiResult.fail("缺少参数: version 或 url");
            }
            if (!pileRepository.existsById(pileId)) {
                return ApiResult.fail("充电桩不存在");
            }
            mqttCommandService.updatePileFirmware(pileId, version, url);
            adminAuditService.log(
                    admin,
                    "UPDATE_PILE_FIRMWARE",
                    "PILE",
                    pileId,
                    Map.of("version", version, "url", url),
                    request.getRemoteAddr()
            );
            return ApiResult.ok("固件升级指令已下发");
        } catch (Exception e) {
            return ApiResult.fail("指令下发失败: " + e.getMessage());
        }
    }

    @PostMapping("/{pileId}/set-params")
    public ApiResult<String> setParams(@PathVariable String pileId,
                                       @RequestBody Map<String, Object> params,
                                       HttpServletRequest request) {
        try {
            AdminProfile admin = AdminAuthContext.currentAdmin(request);
            AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS");
            if (!pileRepository.existsById(pileId)) {
                return ApiResult.fail("充电桩不存在");
            }
            mqttCommandService.setPileParams(pileId, params);
            adminAuditService.log(
                    admin,
                    "SET_PILE_PARAMS",
                    "PILE",
                    pileId,
                    params,
                    request.getRemoteAddr()
            );
            return ApiResult.ok("参数设置指令已下发");
        } catch (Exception e) {
            return ApiResult.fail("指令下发失败: " + e.getMessage());
        }
    }

    @PostMapping("/{pileId}/enable")
    public ApiResult<String> enablePile(@PathVariable String pileId,
                                        @RequestBody Map<String, Boolean> requestBody,
                                        HttpServletRequest request) {
        try {
            AdminProfile admin = AdminAuthContext.currentAdmin(request);
            AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS");
            Boolean enable = requestBody.get("enable");
            if (enable == null) {
                return ApiResult.fail("缺少参数: enable");
            }
            ChargingPile pile = pileRepository.findById(pileId).orElse(null);
            if (pile == null) {
                return ApiResult.fail("充电桩不存在");
            }
            mqttCommandService.enablePile(pileId, enable);
            pile.setStatus(enable ? 0 : 3);
            pileRepository.save(pile);
            adminAuditService.log(
                    admin,
                    enable ? "ENABLE_PILE" : "DISABLE_PILE",
                    "PILE",
                    pileId,
                    Map.of("enable", enable, "status", pile.getStatus()),
                    request.getRemoteAddr()
            );
            return ApiResult.ok(enable ? "充电桩已启用" : "充电桩已停用");
        } catch (Exception e) {
            return ApiResult.fail("操作失败: " + e.getMessage());
        }
    }
}

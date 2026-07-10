package com.evcharging.app.controller;

import com.evcharging.app.config.AdminAuthContext;
import com.evcharging.app.config.AdminBadRequestException;
import com.evcharging.app.config.AdminErrorCode;
import com.evcharging.app.config.AdminRoleGuard;
import com.evcharging.app.domain.dto.AdminProfile;
import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.entity.ChargingOrder;
import com.evcharging.app.repository.ChargingOrderRepository;
import com.evcharging.app.service.AdminAuditService;
import com.evcharging.app.service.ChargingService;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/orders")
public class AdminOrderController {

    private final ChargingOrderRepository orderRepository;
    private final ChargingService chargingService;
    private final AdminAuditService adminAuditService;

    public AdminOrderController(ChargingOrderRepository orderRepository,
                                ChargingService chargingService,
                                AdminAuditService adminAuditService) {
        this.orderRepository = orderRepository;
        this.chargingService = chargingService;
        this.adminAuditService = adminAuditService;
    }

    @GetMapping
    public ApiResult<Map<String, Object>> listOrders(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword,
            HttpServletRequest request) {
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "OPS", "FINANCE", "CSR");
        validatePage(page, size);
        validateStatus(status);

        Specification<ChargingOrder> specification = (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(builder.equal(root.get("status"), status));
            }
            if (keyword != null && !keyword.isBlank()) {
                String normalized = "%" + keyword.trim().toLowerCase() + "%";
                List<Predicate> keywordPredicates = new ArrayList<>();
                keywordPredicates.add(builder.like(builder.lower(root.get("orderId")), normalized));
                keywordPredicates.add(builder.like(builder.lower(root.get("pileId")), normalized));
                keywordPredicates.add(builder.like(builder.lower(root.get("stationId")), normalized));
                try {
                    keywordPredicates.add(builder.equal(root.get("userId"), Long.valueOf(keyword.trim())));
                } catch (NumberFormatException ignored) {
                    // Non-numeric keywords only match order, pile and station identifiers.
                }
                predicates.add(builder.or(keywordPredicates.toArray(Predicate[]::new)));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };

        Page<ChargingOrder> result = orderRepository.findAll(
                specification,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "startTime"))
        );
        return ApiResult.ok(Map.of(
                "orders", result.getContent(),
                "total", result.getTotalElements(),
                "page", result.getNumber(),
                "size", result.getSize()
        ));
    }

    @GetMapping("/{orderId}")
    public ApiResult<ChargingOrder> getOrder(@PathVariable String orderId, HttpServletRequest request) {
        AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN", "OPS", "FINANCE", "CSR");
        validateOrderId(orderId);
        return ApiResult.ok(chargingService.getOrder(orderId));
    }

    @PostMapping("/{orderId}/cancel")
    public ApiResult<ChargingOrder> cancelOrder(@PathVariable String orderId,
                                                @RequestBody(required = false) Map<String, String> body,
                                                HttpServletRequest request) {
        AdminProfile admin = AdminAuthContext.currentAdmin(request);
        AdminRoleGuard.require(admin, "SUPER_ADMIN", "OPS", "CSR");
        validateOrderId(orderId);
        String reason = body == null ? "" : String.valueOf(body.getOrDefault("reason", "")).trim();
        if (reason.isBlank()) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_REQUEST, "请输入异常取消原因");
        }
        if (reason.length() > 500) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_REQUEST, "异常取消原因不能超过 500 个字符");
        }

        ChargingOrder order = chargingService.cancelAbnormalOrder(orderId);
        adminAuditService.log(
                admin,
                "CANCEL_ABNORMAL_ORDER",
                "ORDER",
                orderId,
                Map.of("reason", reason, "status", order.getStatus(), "pileId", order.getPileId()),
                request.getRemoteAddr()
        );
        return ApiResult.ok(order);
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_REQUEST, "分页参数不合法");
        }
    }

    private void validateStatus(Integer status) {
        if (status != null && (status < 0 || status > 3)) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_REQUEST, "订单状态筛选条件不合法");
        }
    }

    private void validateOrderId(String orderId) {
        if (orderId == null || orderId.isBlank()) {
            throw new AdminBadRequestException(AdminErrorCode.ADMIN_INVALID_REQUEST, "订单编号不能为空");
        }
    }
}

package com.evcharging.app.config;

import com.evcharging.app.controller.AdminController;
import com.evcharging.app.controller.FinanceController;
import com.evcharging.app.controller.AdminOrderController;
import com.evcharging.app.domain.dto.ApiResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = {AdminController.class, FinanceController.class, AdminOrderController.class})
public class AdminApiExceptionHandler {

    @ExceptionHandler(AdminAuthException.class)
    public ApiResult<Void> handleAuth(AdminAuthException ex) {
        return ApiResult.fail(401, ex.getErrorCode(), ex.getMessage());
    }

    @ExceptionHandler(AdminPermissionException.class)
    public ApiResult<Void> handlePermission(AdminPermissionException ex) {
        return ApiResult.fail(403, ex.getErrorCode(), ex.getMessage());
    }

    @ExceptionHandler(AdminBadRequestException.class)
    public ApiResult<Void> handleBadRequest(AdminBadRequestException ex) {
        return ApiResult.fail(400, ex.getErrorCode(), ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ApiResult<Void> handleIllegalArgument(IllegalArgumentException ex) {
        return ApiResult.fail(400, AdminErrorCode.ADMIN_INVALID_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ApiResult<Void> handleUnexpected(Exception ex) {
        return ApiResult.fail(500, AdminErrorCode.ADMIN_INTERNAL_ERROR, "系统处理失败，请稍后重试");
    }
}

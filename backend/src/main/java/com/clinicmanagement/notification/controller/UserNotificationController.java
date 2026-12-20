package com.clinicmanagement.notification.controller;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.ApiResponse;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.notification.dto.UserNotificationDtos.UnreadCountResponse;
import com.clinicmanagement.notification.dto.UserNotificationDtos.UserNotificationResponse;
import com.clinicmanagement.notification.service.UserNotificationService;
import com.clinicmanagement.security.SecurityContextHelper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("isAuthenticated()")
@Tag(name = "User Notifications", description = "Trung tâm thông báo trên thanh điều hướng (Bell Icon) cho mọi vai trò")
public class UserNotificationController {

    private final UserNotificationService notificationService;

    public UserNotificationController(UserNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @Operation(summary = "Danh sách thông báo của tài khoản hiện tại")
    public ResponseEntity<ApiResponse<PageResponse<UserNotificationResponse>>> listMyNotifications(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size
    ) {
        int clampedSize = Math.max(1, Math.min(size, 50));
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy danh sách thông báo thành công",
                notificationService.getMyNotifications(currentUserId(), PageRequest.of(page, clampedSize))));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Đếm số thông báo chưa đọc")
    public ResponseEntity<ApiResponse<UnreadCountResponse>> getUnreadCount() {
        long count = notificationService.countUnread(currentUserId());
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy số thông báo chưa đọc thành công",
                new UnreadCountResponse(count)));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Đánh dấu đã đọc 1 thông báo")
    public ResponseEntity<ApiResponse<UserNotificationResponse>> markRead(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Đã đánh dấu đã đọc thông báo",
                notificationService.markAsRead(currentUserId(), id)));
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Đánh dấu đã đọc tất cả thông báo")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> markAllRead() {
        int updated = notificationService.markAllAsRead(currentUserId());
        return ResponseEntity.ok(ApiResponse.success(
                "Đã đánh dấu đã đọc tất cả thông báo",
                Map.of("updated", updated)));
    }

    private String currentUserId() {
        return SecurityContextHelper.getCurrentUserId()
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }
}

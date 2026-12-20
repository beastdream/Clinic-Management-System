package com.clinicmanagement.staff.controller;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.ApiResponse;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.security.SecurityContextHelper;
import com.clinicmanagement.staff.dto.LeaveRequestDtos.*;
import com.clinicmanagement.staff.service.StaffLeaveRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/leave-requests")
@Tag(name = "Staff Leave Requests", description = "Nhân viên (Bác sĩ, Tiếp tân, Thu ngân, Dược sĩ) gửi và theo dõi đơn xin nghỉ phép")
public class StaffLeaveRequestController {

    private final StaffLeaveRequestService leaveRequestService;

    public StaffLeaveRequestController(StaffLeaveRequestService leaveRequestService) {
        this.leaveRequestService = leaveRequestService;
    }

    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('DOCTOR', 'RECEPTIONIST', 'CASHIER', 'PHARMACIST')")
    @Operation(summary = "Danh sách đơn xin nghỉ phép của tôi")
    public ResponseEntity<ApiResponse<PageResponse<LeaveRequestResponse>>> getMyLeaveRequests(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        String userId = currentUserId();
        PageResponse<LeaveRequestResponse> result = leaveRequestService.getMyLeaveRequests(
                userId, status, PageRequest.of(page, size));
        return ResponseEntity.ok(ApiResponse.success("Lấy danh sách đơn xin nghỉ phép thành công", result));
    }

    @GetMapping("/my/summary")
    @PreAuthorize("hasAnyRole('DOCTOR', 'RECEPTIONIST', 'CASHIER', 'PHARMACIST')")
    @Operation(summary = "Thống kê đơn xin nghỉ phép của tôi")
    public ResponseEntity<ApiResponse<LeaveSummaryResponse>> getMySummary() {
        String userId = currentUserId();
        return ResponseEntity.ok(ApiResponse.success("Lấy thống kê nghỉ phép thành công",
                leaveRequestService.getMySummary(userId)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('DOCTOR', 'RECEPTIONIST', 'CASHIER', 'PHARMACIST')")
    @Operation(summary = "Gửi đơn xin nghỉ phép mới")
    public ResponseEntity<ApiResponse<LeaveRequestResponse>> createLeaveRequest(
            @Valid @RequestBody CreateLeaveRequest request
    ) {
        String userId = currentUserId();
        LeaveRequestResponse created = leaveRequestService.createLeaveRequest(request, userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Gửi đơn xin nghỉ phép thành công", created));
    }

    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('DOCTOR', 'RECEPTIONIST', 'CASHIER', 'PHARMACIST')")
    @Operation(summary = "Hủy đơn xin nghỉ phép đang chờ duyệt")
    public ResponseEntity<ApiResponse<LeaveRequestResponse>> cancelMyLeaveRequest(@PathVariable String id) {
        String userId = currentUserId();
        LeaveRequestResponse cancelled = leaveRequestService.cancelMyLeaveRequest(id, userId);
        return ResponseEntity.ok(ApiResponse.success("Đã hủy đơn xin nghỉ phép thành công", cancelled));
    }

    private String currentUserId() {
        return SecurityContextHelper.getCurrentUserId()
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }
}

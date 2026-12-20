package com.clinicmanagement.admin.controller;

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
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/leave-requests")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Leave Approval", description = "Quản trị viên xem, phê duyệt hoặc từ chối đơn xin nghỉ phép của nhân sự")
public class AdminLeaveRequestController {

    private final StaffLeaveRequestService leaveRequestService;

    public AdminLeaveRequestController(StaffLeaveRequestService leaveRequestService) {
        this.leaveRequestService = leaveRequestService;
    }

    @GetMapping
    @Operation(summary = "Danh sách toàn bộ đơn xin nghỉ phép (ưu tiên đơn chờ duyệt lên đầu)")
    public ResponseEntity<ApiResponse<PageResponse<LeaveRequestResponse>>> listLeaveRequests(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        PageResponse<LeaveRequestResponse> result = leaveRequestService.searchForAdmin(
                status, search, PageRequest.of(page, size));
        return ResponseEntity.ok(ApiResponse.success("Lấy danh sách đơn nghỉ phép thành công", result));
    }

    @GetMapping("/summary")
    @Operation(summary = "Thống kê số lượng đơn nghỉ phép theo trạng thái")
    public ResponseEntity<ApiResponse<LeaveSummaryResponse>> getSummary() {
        return ResponseEntity.ok(ApiResponse.success("Lấy thống kê đơn nghỉ phép thành công",
                leaveRequestService.getAdminSummary()));
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Phê duyệt đơn xin nghỉ phép")
    public ResponseEntity<ApiResponse<LeaveRequestResponse>> approve(
            @PathVariable String id,
            @Valid @RequestBody(required = false) ReviewLeaveRequest request
    ) {
        String adminUserId = SecurityContextHelper.getCurrentUserId()
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        LeaveRequestResponse approved = leaveRequestService.approveLeaveRequest(id, request, adminUserId);
        return ResponseEntity.ok(ApiResponse.success("Đã phê duyệt đơn xin nghỉ phép thành công", approved));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Từ chối đơn xin nghỉ phép (bắt buộc nhập lý do)")
    public ResponseEntity<ApiResponse<LeaveRequestResponse>> reject(
            @PathVariable String id,
            @Valid @RequestBody ReviewLeaveRequest request
    ) {
        String adminUserId = SecurityContextHelper.getCurrentUserId()
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        LeaveRequestResponse rejected = leaveRequestService.rejectLeaveRequest(id, request, adminUserId);
        return ResponseEntity.ok(ApiResponse.success("Đã từ chối đơn xin nghỉ phép", rejected));
    }
}

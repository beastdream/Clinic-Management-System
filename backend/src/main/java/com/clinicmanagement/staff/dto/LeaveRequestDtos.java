package com.clinicmanagement.staff.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class LeaveRequestDtos {

    private LeaveRequestDtos() {
    }

    public record CreateLeaveRequest(
            @NotBlank(message = "Vui lòng chọn loại nghỉ phép")
            String leaveType,

            @NotNull(message = "Vui lòng chọn ngày bắt đầu nghỉ")
            LocalDate startDate,

            @NotNull(message = "Vui lòng chọn ngày kết thúc nghỉ")
            LocalDate endDate,

            @NotBlank(message = "Vui lòng nhập lý do xin nghỉ phép")
            @Size(min = 5, max = 1000, message = "Lý do xin nghỉ phép từ 5 đến 1000 ký tự")
            String reason,

            @Size(max = 1000, message = "Ghi chú bàn giao tối đa 1000 ký tự")
            String handoverNotes
    ) {
    }

    public record ReviewLeaveRequest(
            @Size(max = 500, message = "Ghi chú phản hồi tối đa 500 ký tự")
            String reviewNote
    ) {
    }

    public record LeaveRequestResponse(
            String id,
            String requestCode,
            String staffId,
            String staffCode,
            String staffName,
            String staffPhone,
            String staffStatus,
            List<String> staffRoles,
            String specialtyName,
            String roomName,
            String leaveType,
            LocalDate startDate,
            LocalDate endDate,
            Integer totalDays,
            String reason,
            String handoverNotes,
            String status,
            String reviewedBy,
            String reviewedByName,
            Instant reviewedAt,
            String reviewNote,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record LeaveSummaryResponse(
            long totalRequests,
            long pendingCount,
            long approvedCount,
            long rejectedCount,
            long cancelledCount,
            long approvedDaysThisYear
    ) {
    }
}

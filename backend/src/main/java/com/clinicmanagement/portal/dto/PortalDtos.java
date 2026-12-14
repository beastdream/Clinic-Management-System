package com.clinicmanagement.portal.dto;

import com.clinicmanagement.appointment.dto.AppointmentResponse;
import com.clinicmanagement.patient.dto.PatientResponse;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * DTO của Cổng thông tin Bệnh nhân (vai trò PATIENT).
 * Không DTO nào nhận patientId từ client - danh tính bệnh nhân luôn lấy từ token đăng nhập.
 */
public final class PortalDtos {

    private PortalDtos() {
    }

    /** Bệnh nhân chỉ được tự cập nhật thông tin liên lạc; họ tên, ngày sinh, CCCD phải sửa tại quầy. */
    public record ProfileUpdateRequest(
            @NotBlank(message = "Số điện thoại không được để trống")
            @Pattern(regexp = "^(0|\\+84)[0-9]{9,10}$", message = "Số điện thoại không hợp lệ")
            String phone,

            @Email(message = "Email không hợp lệ")
            @Size(max = 100, message = "Email tối đa 100 ký tự")
            String email,

            @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
            String address,

            @Size(max = 100, message = "Tên người liên hệ khẩn cấp tối đa 100 ký tự")
            String emergencyContactName,

            @Pattern(regexp = "^$|^(0|\\+84)[0-9]{9,10}$", message = "Số điện thoại người liên hệ không hợp lệ")
            String emergencyContactPhone
    ) {}

    public record BookAppointmentRequest(
            @NotBlank(message = "Vui lòng chọn chuyên khoa")
            String specialtyId,

            String doctorId, // Bỏ trống: phòng khám tự phân công bác sĩ

            @NotNull(message = "Vui lòng chọn ngày khám")
            @FutureOrPresent(message = "Ngày khám không được ở quá khứ")
            LocalDate appointmentDate,

            @NotNull(message = "Vui lòng chọn giờ khám")
            LocalTime appointmentTime,

            @NotBlank(message = "Vui lòng mô tả lý do khám hoặc triệu chứng")
            @Size(min = 5, max = 500, message = "Lý do khám từ 5 đến 500 ký tự")
            String reason
    ) {}

    public record CancelAppointmentRequest(
            @NotBlank(message = "Vui lòng nhập lý do hủy lịch")
            @Size(min = 5, max = 255, message = "Lý do hủy từ 5 đến 255 ký tự")
            String reason
    ) {}

    public record PortalSummaryResponse(
            PatientResponse profile,
            long upcomingAppointments,
            AppointmentResponse nextAppointment,
            long completedEncounters,
            long activePrescriptions,
            long unpaidInvoices,
            BigDecimal unpaidAmount
    ) {}

    /**
     * Chỉ định cận lâm sàng (xét nghiệm, chẩn đoán hình ảnh...) hiển thị cho bệnh nhân.
     * Kết quả và kết luận chỉ trả về khi chỉ định đã có kết quả (COMPLETED).
     */
    public record PortalServiceOrderResponse(
            String id,
            String orderCode,
            String serviceName,
            String priority,
            String status,
            String results,
            String conclusion,
            LocalDateTime performedAt,
            Instant orderedAt
    ) {}

    /** Thông báo của bệnh nhân: xác nhận đặt lịch, nhắc lịch khám, hủy lịch. */
    public record PortalNotificationResponse(
            String id,
            String type,
            String title,
            String message,
            String appointmentId,
            boolean read,
            Instant createdAt
    ) {}

    public record PortalNotificationCount(long unread) {}
}

package com.clinicmanagement.appointment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;

/**
 * DTO cho nghiệp vụ Tiếp đón tại quầy: tra cứu bệnh nhân, check-in, tiếp nhận vãng lai và hàng chờ.
 */
public final class ReceptionDtos {

    private ReceptionDtos() {
    }

    /** Mức ưu tiên hợp lệ khi cấp số thứ tự. */
    public static final String PRIORITY_PATTERN = "NORMAL|ELDERLY|PREGNANT|EMERGENCY";

    /** Body tùy chọn khi check-in lịch hẹn đã đặt trước. */
    public record CheckInRequest(
            @Pattern(regexp = PRIORITY_PATTERN, message = "Mức ưu tiên không hợp lệ")
            String priority
    ) {
    }

    /** Đăng ký hồ sơ bệnh nhân mới tại quầy (thông tin hành chính + dị ứng để cảnh báo an toàn). */
    public record RegisterPatientRequest(
            @NotBlank(message = "Họ và tên không được để trống")
            @Size(min = 2, max = 100, message = "Họ và tên từ 2 đến 100 ký tự")
            String fullName,
            @jakarta.validation.constraints.NotNull(message = "Ngày sinh không được để trống")
            @jakarta.validation.constraints.Past(message = "Ngày sinh phải trước ngày hôm nay")
            LocalDate dateOfBirth,
            @NotBlank(message = "Vui lòng chọn giới tính")
            @Pattern(regexp = "MALE|FEMALE|OTHER", message = "Giới tính không hợp lệ")
            String gender,
            @NotBlank(message = "Số điện thoại không được để trống")
            @Pattern(regexp = "^(0|\\+84)\\d{9}$", message = "Số điện thoại không hợp lệ (VD: 0912345678)")
            String phone,
            @Pattern(regexp = "^$|^(\\d{9}|\\d{12})$", message = "Số CCCD/CMND phải gồm 12 (hoặc 9) chữ số")
            String identityCardNo,
            @jakarta.validation.constraints.Email(message = "Email không hợp lệ")
            @Size(max = 100, message = "Email tối đa 100 ký tự")
            String email,
            @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
            String address,
            @Size(max = 100, message = "Tên người liên hệ tối đa 100 ký tự")
            String emergencyContactName,
            @Pattern(regexp = "^$|^(0|\\+84)\\d{9}$", message = "Số điện thoại người liên hệ không hợp lệ")
            String emergencyContactPhone,
            @Size(max = 500, message = "Thông tin dị ứng tối đa 500 ký tự")
            String allergies
    ) {
    }

    /** Tiếp nhận bệnh nhân vãng lai (chưa đặt lịch): tạo lượt đăng ký khám hôm nay và cấp số ngay. */
    public record WalkInRequest(
            @NotBlank(message = "Vui lòng chọn bệnh nhân")
            String patientId,
            @NotBlank(message = "Vui lòng chọn chuyên khoa khám")
            String specialtyId,
            String doctorId,
            @Size(max = 500, message = "Lý do khám tối đa 500 ký tự")
            String reason,
            @Pattern(regexp = PRIORITY_PATTERN, message = "Mức ưu tiên không hợp lệ")
            String priority
    ) {
    }

    /**
     * Thông tin hành chính của bệnh nhân dùng tại quầy tiếp đón.
     * Không kèm dữ liệu lâm sàng (tiền sử bệnh, chẩn đoán) theo nguyên tắc bảo mật hồ sơ y tế.
     */
    public record ReceptionPatientResponse(
            String id,
            String patientCode,
            String fullName,
            LocalDate dateOfBirth,
            String gender,
            String phone,
            String identityCardNo,
            String email,
            String address,
            boolean hasPortalAccount
    ) {
    }

    /** Một dòng trong hàng chờ khám (đã được cấp số thứ tự). */
    public record QueueItemResponse(
            String queueId,
            int queueNumber,
            LocalDate queueDate,
            String priority,
            String status,
            String patientId,
            String patientCode,
            String patientName,
            String patientPhone,
            LocalDate patientDateOfBirth,
            String appointmentId,
            String appointmentCode,
            String appointmentType,
            String specialtyName,
            String doctorName,
            String roomId,
            String roomName,
            Instant checkedInAt
    ) {
    }
}

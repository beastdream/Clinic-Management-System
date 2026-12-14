package com.clinicmanagement.notification.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** Dữ liệu một lịch hẹn đủ để soạn nội dung thông báo / email cho bệnh nhân. */
public record AppointmentNotice(
        String appointmentId,
        String appointmentCode,
        String patientId,
        String patientName,
        String patientEmail,
        LocalDate appointmentDate,
        LocalTime appointmentTime,
        String status,
        String specialtyName,
        String doctorName,
        String roomName
) {
    public LocalDateTime startsAt() {
        return LocalDateTime.of(appointmentDate, appointmentTime);
    }
}

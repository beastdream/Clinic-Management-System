package com.clinicmanagement.notification.event;

/** Phát ra khi một thông báo cần gửi kèm email; email chỉ được gửi sau khi transaction đã commit. */
public record PatientNotificationEmailEvent(
        String notificationId,
        String email,
        String patientName,
        String title,
        String message
) {
}

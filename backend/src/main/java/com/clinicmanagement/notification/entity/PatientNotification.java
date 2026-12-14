package com.clinicmanagement.notification.entity;

import com.clinicmanagement.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

/** Thông báo trong ứng dụng gửi tới bệnh nhân (kèm trạng thái gửi email). */
@Entity
@Table(name = "patient_notifications")
public class PatientNotification extends BaseEntity {

    public static final String TYPE_BOOKED = "APPOINTMENT_BOOKED";
    public static final String TYPE_REMINDER = "APPOINTMENT_REMINDER";
    public static final String TYPE_CANCELLED = "APPOINTMENT_CANCELLED";

    public static final String EMAIL_PENDING = "PENDING";
    public static final String EMAIL_SENT = "SENT";
    public static final String EMAIL_FAILED = "FAILED";
    public static final String EMAIL_SKIPPED = "SKIPPED";

    @Column(name = "patient_id", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private String patientId;

    @Column(name = "type", length = 40, nullable = false, updatable = false)
    private String type;

    @Column(name = "title", length = 200, nullable = false)
    private String title;

    @Column(name = "message", length = 1000, nullable = false)
    private String message;

    @Column(name = "appointment_id", columnDefinition = "CHAR(36)", updatable = false)
    private String appointmentId;

    @Column(name = "email_status", length = 20, nullable = false)
    private String emailStatus = EMAIL_SKIPPED;

    @Column(name = "read_at")
    private Instant readAt;

    public PatientNotification() {
    }

    public PatientNotification(String patientId, String type, String title, String message, String appointmentId) {
        this.patientId = patientId;
        this.type = type;
        this.title = title;
        this.message = message;
        this.appointmentId = appointmentId;
    }

    public String getPatientId() { return patientId; }
    public String getType() { return type; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getAppointmentId() { return appointmentId; }
    public String getEmailStatus() { return emailStatus; }
    public void setEmailStatus(String emailStatus) { this.emailStatus = emailStatus; }
    public Instant getReadAt() { return readAt; }
    public void setReadAt(Instant readAt) { this.readAt = readAt; }
    public boolean isRead() { return readAt != null; }
}

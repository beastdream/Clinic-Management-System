-- ==========================================================================================
-- V14: THÔNG BÁO CHO BỆNH NHÂN (xác nhận đặt lịch, nhắc lịch khám tự động, hủy lịch)
-- ==========================================================================================

CREATE TABLE IF NOT EXISTS patient_notifications (
    id CHAR(36) NOT NULL,
    patient_id CHAR(36) NOT NULL,
    type VARCHAR(40) NOT NULL, -- APPOINTMENT_BOOKED, APPOINTMENT_REMINDER, APPOINTMENT_CANCELLED
    title VARCHAR(200) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    appointment_id CHAR(36) NULL,
    email_status VARCHAR(20) NOT NULL DEFAULT 'SKIPPED', -- PENDING, SENT, FAILED, SKIPPED
    read_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_patient_notifications PRIMARY KEY (id),
    CONSTRAINT fk_patient_notifications_patient FOREIGN KEY (patient_id) REFERENCES patients (id) ON DELETE RESTRICT,
    CONSTRAINT fk_patient_notifications_appointment FOREIGN KEY (appointment_id) REFERENCES appointments (id) ON DELETE RESTRICT,
    -- Mỗi lịch hẹn chỉ có 1 thông báo cho mỗi loại -> bộ nhắc lịch chạy lại nhiều lần không gửi trùng
    CONSTRAINT uk_patient_notifications_appointment_type UNIQUE (appointment_id, type),
    INDEX idx_patient_notifications_patient (patient_id, created_at),
    INDEX idx_patient_notifications_unread (patient_id, read_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

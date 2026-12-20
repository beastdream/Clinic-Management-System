-- ============================================================================
-- V16: Quản lý đơn xin nghỉ phép của nhân sự (Bác sĩ, Tiếp tân, Thu ngân, Dược sĩ)
-- và quy trình phê duyệt / từ chối bởi Quản trị viên (ADMIN).
-- ============================================================================

CREATE TABLE IF NOT EXISTS staff_leave_requests (
    id CHAR(36) NOT NULL PRIMARY KEY,
    request_code VARCHAR(30) NOT NULL UNIQUE,
    staff_id CHAR(36) NOT NULL,
    user_id CHAR(36) NOT NULL,
    leave_type VARCHAR(30) NOT NULL COMMENT 'ANNUAL_LEAVE, SICK_LEAVE, PERSONAL_LEAVE, MATERNITY_LEAVE, UNPAID_LEAVE',
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    total_days INT NOT NULL,
    reason TEXT NOT NULL,
    handover_notes TEXT NULL COMMENT 'Ghi chú bàn giao công việc / người trực thay',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING, APPROVED, REJECTED, CANCELLED',
    reviewed_by CHAR(36) NULL,
    reviewed_at DATETIME NULL,
    review_note VARCHAR(500) NULL COMMENT 'Ghi chú phê duyệt hoặc lý do từ chối của Admin',
    created_by CHAR(36) NULL,
    updated_by CHAR(36) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_leave_staff FOREIGN KEY (staff_id) REFERENCES staff_profiles (id) ON DELETE RESTRICT,
    CONSTRAINT fk_leave_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_leave_reviewer FOREIGN KEY (reviewed_by) REFERENCES users (id) ON DELETE SET NULL,
    INDEX idx_leave_staff_status (staff_id, status),
    INDEX idx_leave_user_created (user_id, created_at),
    INDEX idx_leave_status_created (status, created_at),
    INDEX idx_leave_dates (start_date, end_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

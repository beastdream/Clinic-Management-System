-- ============================================================================
-- V17: Trung tâm thông báo tài khoản dùng chung cho toàn bộ người dùng (Bell Icon)
-- Hỗ trợ thông báo duyệt/từ chối nghỉ phép, cập nhật nhân sự/tài khoản, và lịch khám.
-- ============================================================================

CREATE TABLE IF NOT EXISTS user_notifications (
    id CHAR(36) NOT NULL PRIMARY KEY,
    user_id CHAR(36) NOT NULL,
    type VARCHAR(50) NOT NULL COMMENT 'LEAVE_REQUEST_SUBMITTED, LEAVE_REQUEST_APPROVED, LEAVE_REQUEST_REJECTED, STAFF_STATUS_UPDATED, ACCOUNT_ROLE_UPDATED, ACCOUNT_SECURITY_UPDATED, PORTAL_NOTICE',
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO' COMMENT 'INFO, SUCCESS, WARNING, ERROR',
    title VARCHAR(200) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    action_url VARCHAR(255) NULL,
    reference_id CHAR(36) NULL,
    read_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_notif_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_user_notif_unread (user_id, read_at, created_at),
    INDEX idx_user_notif_user_created (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

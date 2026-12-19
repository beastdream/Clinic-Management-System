-- =============================================================================
-- Migration V15: Bộ đếm sinh mã nghiệp vụ (mã lịch hẹn, mã bệnh nhân, mã đơn thuốc...)
-- Thay cho cách sinh mã "COUNT(*) + 1" vốn cấp trùng mã khi hai người thao tác cùng lúc
-- (phát hiện khi kiểm thử đồng thời: 2 quầy tiếp đón cùng lúc -> 1 quầy lỗi trùng khóa).
-- Mỗi tiền tố (VD: LH-20261217-, BN-2026-) có một dòng; tăng nguyên tử bằng
-- INSERT ... ON DUPLICATE KEY UPDATE trong transaction riêng.
-- =============================================================================

CREATE TABLE IF NOT EXISTS code_sequences (
    seq_key     VARCHAR(64)  NOT NULL,
    seq_value   BIGINT       NOT NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (seq_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- =====================================================================
-- V18: Chuyển xác thực email từ liên kết sang mã OTP 6 chữ số
-- =====================================================================

-- Đếm số lần nhập sai mã; vượt giới hạn thì mã bị vô hiệu, người dùng phải yêu cầu mã mới
ALTER TABLE email_verification_tokens
    ADD COLUMN failed_attempts INT NOT NULL DEFAULT 0 COMMENT 'Số lần nhập sai mã OTP' AFTER used_at;

-- Các liên kết xác thực cũ không còn dùng được: vô hiệu hóa để người dùng yêu cầu mã OTP mới
UPDATE email_verification_tokens SET used_at = CURRENT_TIMESTAMP WHERE used_at IS NULL;

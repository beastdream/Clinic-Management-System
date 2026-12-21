package com.clinicmanagement.auth.event;

/**
 * Phát ra khi cần gửi mã OTP xác thực email. Module notification gửi email sau khi transaction commit.
 */
public record EmailVerificationRequestedEvent(String email, String displayName, String otpCode, long expirationMinutes) {

    @Override
    public String toString() {
        // Không in mã OTP khi log sự kiện
        return "EmailVerificationRequestedEvent[email=" + email + "]";
    }
}

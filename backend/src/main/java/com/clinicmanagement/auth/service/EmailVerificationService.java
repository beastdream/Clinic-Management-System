package com.clinicmanagement.auth.service;

import com.clinicmanagement.auth.entity.EmailVerificationToken;
import com.clinicmanagement.auth.event.EmailVerificationRequestedEvent;
import com.clinicmanagement.auth.repository.EmailVerificationTokenRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.user.entity.User;
import com.clinicmanagement.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * Xác thực email bằng mã OTP 6 chữ số.
 * <ul>
 *   <li>Chỉ lưu SHA-256 của "userId:mã", không lưu mã gốc.</li>
 *   <li>Mã có hiệu lực ngắn (mặc định 10 phút) và bị vô hiệu sau số lần nhập sai cho phép (mặc định 5).</li>
 *   <li>Gửi mã mới sẽ vô hiệu mã cũ; giữa hai lần gửi phải cách nhau thời gian chờ.</li>
 * </ul>
 */
@Service
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern OTP_PATTERN = Pattern.compile("\\d{6}");

    private final EmailVerificationTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${app.email-verification.otp-expiration-minutes:10}")
    private long expirationMinutes;

    @Value("${app.email-verification.otp-max-attempts:5}")
    private int maxAttempts;

    @Value("${app.email-verification.resend-cooldown-seconds:60}")
    private long resendCooldownSeconds;

    public EmailVerificationService(EmailVerificationTokenRepository tokenRepository, UserRepository userRepository,
                                    ApplicationEventPublisher eventPublisher) {
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    /** Sinh mã OTP mới (vô hiệu mã cũ) và yêu cầu gửi email sau khi commit. */
    @Transactional
    public void issueAndSend(User user, String displayName) {
        Instant now = Instant.now();
        tokenRepository.invalidateActiveTokens(user.getId(), now);

        String code = generateOtp();
        EmailVerificationToken token = new EmailVerificationToken();
        token.setUserId(user.getId());
        token.setTokenHash(hashOtp(user.getId(), code));
        token.setExpiresAt(now.plus(expirationMinutes, ChronoUnit.MINUTES));
        tokenRepository.save(token);

        eventPublisher.publishEvent(new EmailVerificationRequestedEvent(
                user.getEmail(), displayName != null ? displayName : user.getUsername(), code, expirationMinutes));
    }

    /**
     * Kiểm tra mã OTP của email; trả về người dùng đã được đánh dấu xác thực.
     * Không phân biệt "email không tồn tại" với "sai mã" để tránh dò tài khoản.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public User verify(String email, String code) {
        String normalizedCode = code == null ? "" : code.trim();
        if (email == null || email.isBlank() || !OTP_PATTERN.matcher(normalizedCode).matches()) {
            throw new BusinessException(ErrorCode.VERIFICATION_TOKEN_INVALID);
        }
        User user = userRepository.findByEmail(email.trim().toLowerCase())
                .orElseThrow(() -> new BusinessException(ErrorCode.VERIFICATION_TOKEN_INVALID));
        if (user.isEmailVerified()) {
            // Đã xác thực trước đó (VD: bấm xác nhận 2 lần) -> không coi là lỗi
            return user;
        }

        EmailVerificationToken token = tokenRepository.findActiveForUpdate(user.getId()).stream().findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.VERIFICATION_TOKEN_INVALID,
                        "Không có mã xác thực còn hiệu lực, vui lòng bấm \"Gửi lại mã\" để nhận mã mới"));
        Instant now = Instant.now();
        if (token.isExpired(now)) {
            throw new BusinessException(ErrorCode.VERIFICATION_TOKEN_EXPIRED);
        }

        boolean matches = MessageDigest.isEqual(
                token.getTokenHash().getBytes(StandardCharsets.US_ASCII),
                hashOtp(user.getId(), normalizedCode).getBytes(StandardCharsets.US_ASCII));
        if (!matches) {
            int attempts = token.getFailedAttempts() + 1;
            token.setFailedAttempts(attempts);
            if (attempts >= maxAttempts) {
                token.setUsedAt(now);
                tokenRepository.save(token);
                log.warn("Mã OTP của tài khoản [{}] bị vô hiệu do nhập sai {} lần", user.getUsername(), attempts);
                throw new BusinessException(ErrorCode.VERIFICATION_TOO_MANY_ATTEMPTS);
            }
            tokenRepository.save(token);
            throw new BusinessException(ErrorCode.VERIFICATION_TOKEN_INVALID,
                    "Mã xác thực không đúng. Bạn còn " + (maxAttempts - attempts) + " lần thử");
        }

        token.setUsedAt(now);
        tokenRepository.save(token);
        tokenRepository.invalidateActiveTokens(user.getId(), now);
        user.setEmailVerifiedAt(now);
        userRepository.save(user);
        log.info("Tài khoản [{}] đã xác thực email bằng mã OTP", user.getUsername());
        return user;
    }

    /**
     * Gửi lại mã OTP. Luôn im lặng (không báo email có tồn tại hay không) để tránh dò tài khoản.
     */
    @Transactional
    public void resend(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        userRepository.findByEmail(email.trim().toLowerCase())
                .filter(u -> !u.isEmailVerified() && "LOCAL".equals(u.getAuthProvider()))
                .ifPresent(user -> {
                    boolean inCooldown = tokenRepository.findFirstByUserIdOrderByCreatedAtDesc(user.getId())
                            .map(t -> t.getCreatedAt().plusSeconds(resendCooldownSeconds).isAfter(Instant.now()))
                            .orElse(false);
                    if (inCooldown) {
                        log.debug("Bỏ qua gửi lại mã OTP cho [{}]: đang trong thời gian chờ", user.getUsername());
                        return;
                    }
                    issueAndSend(user, null);
                });
    }

    static String generateOtp() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    /** Băm kèm userId để mã trùng nhau giữa các tài khoản không đụng ràng buộc UNIQUE và không dò ngược được. */
    static String hashOtp(String userId, String code) {
        return sha256(userId + ":" + code);
    }

    static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 không khả dụng", e);
        }
    }
}

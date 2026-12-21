package com.clinicmanagement.auth.service;

import com.clinicmanagement.auth.entity.EmailVerificationToken;
import com.clinicmanagement.auth.event.EmailVerificationRequestedEvent;
import com.clinicmanagement.auth.repository.EmailVerificationTokenRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.user.entity.User;
import com.clinicmanagement.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

    private static final String EMAIL = "thu.nghiem@example.com";

    @Mock EmailVerificationTokenRepository tokenRepository;
    @Mock UserRepository userRepository;
    @Mock ApplicationEventPublisher eventPublisher;

    EmailVerificationService service;

    @BeforeEach
    void setUp() {
        service = new EmailVerificationService(tokenRepository, userRepository, eventPublisher);
        ReflectionTestUtils.setField(service, "expirationMinutes", 10L);
        ReflectionTestUtils.setField(service, "maxAttempts", 5);
        ReflectionTestUtils.setField(service, "resendCooldownSeconds", 60L);
    }

    private User unverifiedUser() {
        User user = new User();
        user.setId("user-1");
        user.setUsername("benhnhan_moi");
        user.setEmail(EMAIL);
        return user;
    }

    private EmailVerificationToken activeToken(String code, Instant expiresAt) {
        EmailVerificationToken t = new EmailVerificationToken();
        t.setUserId("user-1");
        t.setTokenHash(EmailVerificationService.hashOtp("user-1", code));
        t.setExpiresAt(expiresAt);
        return t;
    }

    private void givenActiveToken(User user, EmailVerificationToken t) {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(tokenRepository.findActiveForUpdate("user-1")).thenReturn(List.of(t));
    }

    private static ErrorCode errorOf(Throwable ex) {
        return ((BusinessException) ex).getErrorCode();
    }

    @Test
    void issueAndSend_storesOnlyHashAndPublishesSixDigitOtp() {
        Instant before = Instant.now();
        service.issueAndSend(unverifiedUser(), "Trần Văn Thử");

        ArgumentCaptor<EmailVerificationToken> tokenCaptor = ArgumentCaptor.forClass(EmailVerificationToken.class);
        verify(tokenRepository).save(tokenCaptor.capture());
        ArgumentCaptor<EmailVerificationRequestedEvent> eventCaptor = ArgumentCaptor.forClass(EmailVerificationRequestedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());

        String code = eventCaptor.getValue().otpCode();
        assertThat(code).matches("\\d{6}");
        assertThat(eventCaptor.getValue().expirationMinutes()).isEqualTo(10L);
        assertThat(eventCaptor.getValue().toString()).doesNotContain(code);
        EmailVerificationToken saved = tokenCaptor.getValue();
        assertThat(saved.getTokenHash()).isEqualTo(EmailVerificationService.hashOtp("user-1", code)).doesNotContain(code);
        assertThat(saved.getExpiresAt()).isBetween(before.plus(9, ChronoUnit.MINUTES), Instant.now().plus(10, ChronoUnit.MINUTES));
        verify(tokenRepository).invalidateActiveTokens(eq("user-1"), any());
    }

    @Test
    void verify_correctCodeMarksUserVerifiedAndConsumesToken() {
        User user = unverifiedUser();
        EmailVerificationToken t = activeToken("123456", Instant.now().plusSeconds(600));
        givenActiveToken(user, t);

        service.verify("Thu.Nghiem@Example.com", " 123456 ");

        assertThat(user.isEmailVerified()).isTrue();
        assertThat(t.isUsed()).isTrue();
        verify(userRepository).save(user);
    }

    @Test
    void verify_wrongCodeCountsAttemptAndReportsRemaining() {
        User user = unverifiedUser();
        EmailVerificationToken t = activeToken("123456", Instant.now().plusSeconds(600));
        givenActiveToken(user, t);

        assertThatThrownBy(() -> service.verify(EMAIL, "654321"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("còn 4 lần")
                .extracting(EmailVerificationServiceTest::errorOf)
                .isEqualTo(ErrorCode.VERIFICATION_TOKEN_INVALID);
        assertThat(t.getFailedAttempts()).isEqualTo(1);
        assertThat(t.isUsed()).isFalse();
        assertThat(user.isEmailVerified()).isFalse();
    }

    @Test
    void verify_fifthWrongCodeInvalidatesOtp() {
        User user = unverifiedUser();
        EmailVerificationToken t = activeToken("123456", Instant.now().plusSeconds(600));
        t.setFailedAttempts(4);
        givenActiveToken(user, t);

        assertThatThrownBy(() -> service.verify(EMAIL, "000000"))
                .extracting(EmailVerificationServiceTest::errorOf)
                .isEqualTo(ErrorCode.VERIFICATION_TOO_MANY_ATTEMPTS);
        assertThat(t.isUsed()).isTrue();
        assertThat(user.isEmailVerified()).isFalse();
    }

    @Test
    void verify_rejectsExpiredOtpEvenIfCorrect() {
        User user = unverifiedUser();
        givenActiveToken(user, activeToken("123456", Instant.now().minusSeconds(1)));

        assertThatThrownBy(() -> service.verify(EMAIL, "123456"))
                .extracting(EmailVerificationServiceTest::errorOf)
                .isEqualTo(ErrorCode.VERIFICATION_TOKEN_EXPIRED);
        assertThat(user.isEmailVerified()).isFalse();
    }

    @Test
    void verify_rejectsMalformedCodeWithoutTouchingDatabase() {
        assertThatThrownBy(() -> service.verify(EMAIL, "12ab56"))
                .extracting(EmailVerificationServiceTest::errorOf)
                .isEqualTo(ErrorCode.VERIFICATION_TOKEN_INVALID);
        verifyNoInteractions(userRepository, tokenRepository);
    }

    @Test
    void verify_unknownEmailLooksLikeWrongCode() {
        when(userRepository.findByEmail("khong@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verify("khong@example.com", "123456"))
                .extracting(EmailVerificationServiceTest::errorOf)
                .isEqualTo(ErrorCode.VERIFICATION_TOKEN_INVALID);
    }

    @Test
    void verify_withoutActiveOtpAsksToResend() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(unverifiedUser()));
        when(tokenRepository.findActiveForUpdate("user-1")).thenReturn(List.of());

        assertThatThrownBy(() -> service.verify(EMAIL, "123456"))
                .hasMessageContaining("Gửi lại mã")
                .extracting(EmailVerificationServiceTest::errorOf)
                .isEqualTo(ErrorCode.VERIFICATION_TOKEN_INVALID);
    }

    @Test
    void verify_alreadyVerifiedUserIsIdempotent() {
        User user = unverifiedUser();
        user.setEmailVerifiedAt(Instant.now());
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));

        assertThat(service.verify(EMAIL, "999999")).isSameAs(user);
        verifyNoInteractions(tokenRepository);
    }

    @Test
    void generateOtp_alwaysSixDigits() {
        for (int i = 0; i < 200; i++) {
            assertThat(EmailVerificationService.generateOtp()).matches("\\d{6}");
        }
    }

    @Test
    void resend_isSilentForUnknownEmail() {
        when(userRepository.findByEmail("khong@example.com")).thenReturn(Optional.empty());

        service.resend("khong@example.com");

        verifyNoInteractions(eventPublisher);
        verify(tokenRepository, never()).save(any());
    }

    @Test
    void resend_respectsCooldown() {
        User user = unverifiedUser();
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        EmailVerificationToken recent = activeToken("123456", Instant.now().plusSeconds(600));
        recent.setCreatedAt(Instant.now().minusSeconds(10));
        when(tokenRepository.findFirstByUserIdOrderByCreatedAtDesc("user-1")).thenReturn(Optional.of(recent));

        service.resend("Thu.Nghiem@example.com");

        verifyNoInteractions(eventPublisher);
    }
}

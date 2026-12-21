package com.clinicmanagement.notification.service;

import com.clinicmanagement.auth.event.EmailVerificationRequestedEvent;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;

/**
 * Gửi email chứa mã OTP xác thực sau khi transaction đăng ký/gửi lại đã commit.
 * Chạy bất đồng bộ để người dùng không phải chờ máy chủ SMTP phản hồi.
 * Chưa cấu hình SMTP (MAIL_HOST trống) -> in mã ra log để dev kiểm thử.
 */
@Component
public class EmailVerificationMailListener {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationMailListener.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${app.mail.from:MediCare Clinic <no-reply@medicare-clinic.local>}")
    private String mailFrom;

    public EmailVerificationMailListener(ObjectProvider<JavaMailSender> mailSenderProvider) {
        this.mailSenderProvider = mailSenderProvider;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEmailVerificationRequested(EmailVerificationRequestedEvent event) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (mailHost == null || mailHost.isBlank() || sender == null) {
            log.warn("[DEV - CHƯA CẤU HÌNH SMTP] Mã OTP xác thực email cho {}: {}", event.email(), event.otpCode());
            return;
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(event.email());
            helper.setSubject("Mã xác thực tài khoản MediCare Clinic: " + event.otpCode());
            helper.setText(plainText(event), htmlBody(event));
            sender.send(message);
            log.info("Đã gửi mã OTP xác thực tới {}", event.email());
        } catch (Exception ex) {
            // Người dùng có thể bấm "Gửi lại email" nếu gửi thất bại
            log.error("Gửi mã OTP xác thực tới {} thất bại: {}", event.email(), ex.getMessage());
        }
    }

    private String plainText(EmailVerificationRequestedEvent e) {
        return "Xin chào " + e.displayName() + ",\n\n"
                + "Cảm ơn bạn đã đăng ký tài khoản bệnh nhân tại MediCare Clinic.\n"
                + "Mã xác thực email của bạn là: " + e.otpCode() + "\n"
                + "Mã có hiệu lực trong " + e.expirationMinutes() + " phút. Không chia sẻ mã này với bất kỳ ai, "
                + "kể cả nhân viên phòng khám.\n\n"
                + "Nếu bạn không thực hiện đăng ký, hãy bỏ qua email này.\n\nMediCare Clinic";
    }

    private String htmlBody(EmailVerificationRequestedEvent e) {
        String name = HtmlUtils.htmlEscape(e.displayName());
        String code = HtmlUtils.htmlEscape(e.otpCode());
        return """
                <div style="font-family:Arial,Helvetica,sans-serif;max-width:560px;margin:0 auto;color:#1e293b">
                  <div style="background:#0f766e;color:#fff;padding:20px 24px;border-radius:12px 12px 0 0">
                    <strong style="font-size:18px">MediCare Clinic</strong>
                  </div>
                  <div style="border:1px solid #e2e8f0;border-top:0;padding:24px;border-radius:0 0 12px 12px">
                    <p>Xin chào <strong>%s</strong>,</p>
                    <p>Cảm ơn bạn đã đăng ký tài khoản bệnh nhân tại MediCare Clinic. Nhập mã dưới đây vào trang đăng ký để xác thực địa chỉ email:</p>
                    <p style="text-align:center;margin:28px 0">
                      <span style="display:inline-block;background:#f0fdfa;border:1px solid #99f6e4;color:#0f766e;font-size:32px;font-weight:bold;letter-spacing:10px;padding:14px 26px;border-radius:10px;font-family:Consolas,monospace">%s</span>
                    </p>
                    <p style="font-size:13px;color:#64748b">Mã có hiệu lực trong <strong>%d phút</strong>. Không chia sẻ mã này với bất kỳ ai, kể cả nhân viên phòng khám.</p>
                    <p style="font-size:13px;color:#64748b">Nếu bạn không thực hiện đăng ký, hãy bỏ qua email này.</p>
                  </div>
                </div>
                """.formatted(name, code, e.expirationMinutes());
    }
}

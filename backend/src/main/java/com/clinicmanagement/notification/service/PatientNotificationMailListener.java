package com.clinicmanagement.notification.service;

import com.clinicmanagement.notification.entity.PatientNotification;
import com.clinicmanagement.notification.event.PatientNotificationEmailEvent;
import com.clinicmanagement.notification.repository.PatientNotificationRepository;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;

/**
 * Gửi email cho thông báo lịch hẹn sau khi transaction đã commit.
 * Chưa cấu hình SMTP (MAIL_HOST trống) -> chỉ ghi log, thông báo trong ứng dụng vẫn hoạt động.
 */
@Component
public class PatientNotificationMailListener {

    private static final Logger log = LoggerFactory.getLogger(PatientNotificationMailListener.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final PatientNotificationRepository notificationRepository;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${app.mail.from:MediCare Clinic <no-reply@medicare-clinic.local>}")
    private String mailFrom;

    public PatientNotificationMailListener(ObjectProvider<JavaMailSender> mailSenderProvider,
                                           PatientNotificationRepository notificationRepository) {
        this.mailSenderProvider = mailSenderProvider;
        this.notificationRepository = notificationRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNotificationEmail(PatientNotificationEmailEvent event) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (mailHost == null || mailHost.isBlank() || sender == null) {
            log.info("[DEV - CHƯA CẤU HÌNH SMTP] Bỏ qua email '{}' tới {}", event.title(), event.email());
            notificationRepository.updateEmailStatus(event.notificationId(), PatientNotification.EMAIL_SKIPPED);
            return;
        }
        String status;
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(event.email());
            helper.setSubject("[MediCare Clinic] " + event.title());
            helper.setText(plainText(event), htmlBody(event));
            sender.send(message);
            status = PatientNotification.EMAIL_SENT;
            log.info("Đã gửi email '{}' tới {}", event.title(), event.email());
        } catch (Exception ex) {
            // Thông báo trong ứng dụng vẫn còn, bệnh nhân không bị mất nhắc lịch
            status = PatientNotification.EMAIL_FAILED;
            log.error("Gửi email '{}' tới {} thất bại: {}", event.title(), event.email(), ex.getMessage());
        }
        notificationRepository.updateEmailStatus(event.notificationId(), status);
    }

    private String plainText(PatientNotificationEmailEvent e) {
        return "Xin chào " + e.patientName() + ",\n\n" + e.message() + "\n\nMediCare Clinic";
    }

    private String htmlBody(PatientNotificationEmailEvent e) {
        return """
                <div style="font-family:Arial,Helvetica,sans-serif;max-width:560px;margin:0 auto;color:#1e293b">
                  <div style="background:#0f766e;color:#fff;padding:20px 24px;border-radius:12px 12px 0 0">
                    <strong style="font-size:18px">MediCare Clinic</strong>
                  </div>
                  <div style="border:1px solid #e2e8f0;border-top:0;padding:24px;border-radius:0 0 12px 12px">
                    <p>Xin chào <strong>%s</strong>,</p>
                    <h3 style="color:#0f766e;margin:16px 0 8px">%s</h3>
                    <p style="line-height:1.6">%s</p>
                    <p style="font-size:13px;color:#64748b">Đây là email tự động, vui lòng không trả lời.</p>
                  </div>
                </div>
                """.formatted(HtmlUtils.htmlEscape(e.patientName()), HtmlUtils.htmlEscape(e.title()),
                HtmlUtils.htmlEscape(e.message()));
    }
}

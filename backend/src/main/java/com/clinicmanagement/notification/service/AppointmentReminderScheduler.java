package com.clinicmanagement.notification.service;

import com.clinicmanagement.notification.dto.AppointmentNotice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Bộ nhắc lịch khám tự động: định kỳ (mặc định 15 phút) quét lịch hẹn PENDING/CONFIRMED bắt đầu trong
 * 24 giờ tới và tạo thông báo nhắc lịch (kèm email nếu bệnh nhân có email).
 * Tắt bằng app.reminders.enabled=false.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "app.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class AppointmentReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(AppointmentReminderScheduler.class);

    private final PatientNotificationService notificationService;

    public AppointmentReminderScheduler(PatientNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Scheduled(initialDelayString = "${app.reminders.initial-delay-ms:30000}",
            fixedDelayString = "${app.reminders.interval-ms:900000}")
    public void scheduledRun() {
        try {
            sendDueReminders();
        } catch (Exception ex) {
            log.error("Bộ nhắc lịch khám gặp lỗi: {}", ex.getMessage(), ex);
        }
    }

    /** @return số nhắc lịch đã tạo trong lượt quét này */
    public int sendDueReminders() {
        List<AppointmentNotice> due = notificationService.findDueReminders();
        int created = 0;
        for (AppointmentNotice notice : due) {
            try {
                if (notificationService.createReminder(notice).isPresent()) {
                    created++;
                }
            } catch (DataIntegrityViolationException duplicate) {
                // Một tiến trình khác vừa nhắc lịch hẹn này (UNIQUE appointment_id + type)
                log.debug("Bỏ qua nhắc lịch trùng cho [{}]", notice.appointmentCode());
            } catch (Exception ex) {
                log.error("Không tạo được nhắc lịch cho [{}]: {}", notice.appointmentCode(), ex.getMessage());
            }
        }
        if (created > 0) {
            log.info("Bộ nhắc lịch khám: đã tạo {} nhắc lịch", created);
        }
        return created;
    }
}

package com.clinicmanagement.notification.service;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.notification.dto.AppointmentNotice;
import com.clinicmanagement.notification.entity.PatientNotification;
import com.clinicmanagement.notification.event.PatientNotificationEmailEvent;
import com.clinicmanagement.notification.repository.AppointmentNoticeRepository;
import com.clinicmanagement.notification.repository.PatientNotificationRepository;
import com.clinicmanagement.patient.repository.PatientUserLinkRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Thông báo cho bệnh nhân: xác nhận đặt lịch, nhắc lịch khám trước 24 giờ, thông báo hủy lịch.
 * Mỗi lịch hẹn chỉ nhận tối đa 1 thông báo cho mỗi loại (ràng buộc UNIQUE trong DB).
 */
@Service
public class PatientNotificationService {

    private static final Logger log = LoggerFactory.getLogger(PatientNotificationService.class);

    public static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    /** Gửi nhắc lịch cho các lịch hẹn bắt đầu trong vòng 24 giờ tới. */
    static final Duration REMINDER_WINDOW = Duration.ofHours(24);
    static final Set<String> REMINDABLE_STATUSES = Set.of("PENDING", "CONFIRMED");

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final PatientNotificationRepository notificationRepository;
    private final AppointmentNoticeRepository noticeRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private UserNotificationService userNotificationService;
    private PatientUserLinkRepository patientUserLinkRepository;

    @Autowired(required = false)
    public void setUserNotificationMirror(
            UserNotificationService userNotificationService,
            PatientUserLinkRepository patientUserLinkRepository
    ) {
        this.userNotificationService = userNotificationService;
        this.patientUserLinkRepository = patientUserLinkRepository;
    }

    @Autowired
    public PatientNotificationService(PatientNotificationRepository notificationRepository,
                                      AppointmentNoticeRepository noticeRepository,
                                      ApplicationEventPublisher eventPublisher) {
        this(notificationRepository, noticeRepository, eventPublisher, Clock.system(CLINIC_ZONE));
    }

    PatientNotificationService(PatientNotificationRepository notificationRepository,
                               AppointmentNoticeRepository noticeRepository,
                               ApplicationEventPublisher eventPublisher,
                               Clock clock) {
        this.notificationRepository = notificationRepository;
        this.noticeRepository = noticeRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    // ==================== TẠO THÔNG BÁO ====================

    @Transactional
    public Optional<PatientNotification> notifyAppointmentBooked(String appointmentId) {
        return noticeRepository.findNotice(appointmentId).flatMap(n -> create(n, PatientNotification.TYPE_BOOKED,
                "Đặt lịch khám thành công - " + n.appointmentCode(),
                "Lịch khám của bạn đã được ghi nhận vào lúc " + when(n) + ". " + details(n)
                        + "Vui lòng có mặt trước giờ hẹn 15 phút để làm thủ tục tiếp đón. "
                        + "Hệ thống sẽ nhắc lịch trước giờ khám 24 giờ."));
    }

    @Transactional
    public Optional<PatientNotification> notifyAppointmentCancelled(String appointmentId, String reason) {
        return noticeRepository.findNotice(appointmentId).flatMap(n -> create(n, PatientNotification.TYPE_CANCELLED,
                "Đã hủy lịch hẹn " + n.appointmentCode(),
                "Lịch khám lúc " + when(n) + " đã được hủy."
                        + (reason == null || reason.isBlank() ? "" : " Lý do: " + reason.trim() + ".")
                        + " Bạn có thể đặt lịch mới trên cổng thông tin bệnh nhân."));
    }

    /** Tạo nhắc lịch cho một lịch hẹn; trả về rỗng nếu đã nhắc trước đó. */
    @Transactional
    public Optional<PatientNotification> createReminder(AppointmentNotice n) {
        LocalDate today = LocalDate.now(clock);
        String dayWord = n.appointmentDate().equals(today) ? "hôm nay"
                : n.appointmentDate().equals(today.plusDays(1)) ? "ngày mai" : "ngày " + DATE_FMT.format(n.appointmentDate());
        return create(n, PatientNotification.TYPE_REMINDER,
                "Nhắc lịch khám " + dayWord + " lúc " + TIME_FMT.format(n.appointmentTime()),
                "Bạn có lịch khám " + n.appointmentCode() + " vào lúc " + when(n) + ". " + details(n)
                        + "Vui lòng mang theo CCCD/thẻ BHYT và có mặt trước giờ hẹn 15 phút. "
                        + "Nếu không thể đến, hãy hủy lịch trên cổng bệnh nhân trước giờ hẹn ít nhất 2 giờ.");
    }

    /** Lịch hẹn còn hiệu lực, bắt đầu trong 24 giờ tới và chưa được nhắc. */
    @Transactional(readOnly = true)
    public List<AppointmentNotice> findDueReminders() {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime until = now.plus(REMINDER_WINDOW);
        return noticeRepository.findReminderCandidates(now.toLocalDate(), until.toLocalDate(),
                        REMINDABLE_STATUSES, PatientNotification.TYPE_REMINDER).stream()
                .filter(n -> n.startsAt().isAfter(now) && !n.startsAt().isAfter(until))
                .toList();
    }

    private Optional<PatientNotification> create(AppointmentNotice n, String type, String title, String message) {
        if (notificationRepository.existsByAppointmentIdAndType(n.appointmentId(), type)) {
            return Optional.empty();
        }
        PatientNotification notification = new PatientNotification(n.patientId(), type, title, message, n.appointmentId());
        boolean hasEmail = n.patientEmail() != null && !n.patientEmail().isBlank();
        notification.setEmailStatus(hasEmail ? PatientNotification.EMAIL_PENDING : PatientNotification.EMAIL_SKIPPED);
        // flush ngay để lỗi trùng (UNIQUE appointment_id + type) xảy ra tại đây
        PatientNotification saved = notificationRepository.saveAndFlush(notification);
        if (userNotificationService != null && patientUserLinkRepository != null) {
            patientUserLinkRepository.findByPatientId(n.patientId()).ifPresent(link -> {
                String severity = PatientNotification.TYPE_CANCELLED.equals(type)
                        ? UserNotificationService.SEVERITY_WARNING
                        : UserNotificationService.SEVERITY_SUCCESS;
                userNotificationService.notifyUser(
                        link.getUserId(),
                        "PORTAL_" + type,
                        severity,
                        title,
                        message,
                        "/portal/notifications",
                        saved.getId()
                );
            });
        }
        if (hasEmail) {
            eventPublisher.publishEvent(new PatientNotificationEmailEvent(saved.getId(), n.patientEmail().trim(),
                    n.patientName(), title, message));
        }
        log.info("Tạo thông báo {} cho lịch hẹn [{}]", type, n.appointmentCode());
        return Optional.of(saved);
    }

    private static String when(AppointmentNotice n) {
        return TIME_FMT.format(n.appointmentTime()) + " ngày " + DATE_FMT.format(n.appointmentDate());
    }

    private static String details(AppointmentNotice n) {
        StringBuilder sb = new StringBuilder();
        if (n.specialtyName() != null) sb.append("Chuyên khoa: ").append(n.specialtyName()).append(". ");
        if (n.doctorName() != null) sb.append("Bác sĩ: ").append(n.doctorName()).append(". ");
        if (n.roomName() != null) sb.append("Phòng: ").append(n.roomName()).append(". ");
        return sb.toString();
    }

    // ==================== TRA CỨU CỦA BỆNH NHÂN ====================

    @Transactional(readOnly = true)
    public Page<PatientNotification> list(String patientId, boolean unreadOnly, Pageable pageable) {
        return unreadOnly
                ? notificationRepository.findByPatientIdAndReadAtIsNull(patientId, pageable)
                : notificationRepository.findByPatientId(patientId, pageable);
    }

    @Transactional(readOnly = true)
    public long unreadCount(String patientId) {
        return notificationRepository.countByPatientIdAndReadAtIsNull(patientId);
    }

    @Transactional
    public PatientNotification markRead(String patientId, String notificationId) {
        PatientNotification n = notificationRepository.findByIdAndPatientId(notificationId, patientId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy thông báo"));
        if (n.getReadAt() == null) {
            n.setReadAt(Instant.now(clock));
        }
        return n;
    }

    @Transactional
    public int markAllRead(String patientId) {
        return notificationRepository.markAllRead(patientId, Instant.now(clock));
    }
}

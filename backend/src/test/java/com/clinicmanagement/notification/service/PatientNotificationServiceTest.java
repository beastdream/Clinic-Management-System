package com.clinicmanagement.notification.service;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.notification.dto.AppointmentNotice;
import com.clinicmanagement.notification.entity.PatientNotification;
import com.clinicmanagement.notification.event.PatientNotificationEmailEvent;
import com.clinicmanagement.notification.repository.AppointmentNoticeRepository;
import com.clinicmanagement.notification.repository.PatientNotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PatientNotificationServiceTest {

    private static final ZoneId ZONE = PatientNotificationService.CLINIC_ZONE;
    /** 10:00 thứ Hai 14/12/2026 giờ Việt Nam. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);

    @Mock PatientNotificationRepository notificationRepository;
    @Mock AppointmentNoticeRepository noticeRepository;
    @Mock ApplicationEventPublisher eventPublisher;

    private PatientNotificationService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        service = new PatientNotificationService(notificationRepository, noticeRepository, eventPublisher, clock);
    }

    private static AppointmentNotice notice(String id, LocalDateTime start, String email) {
        return new AppointmentNotice(id, "LH-" + id, "patient-a", "Nguyễn Văn Mẫu", email,
                start.toLocalDate(), start.toLocalTime(), "CONFIRMED", "Nội tổng quát", "BS. Trần Thị Mẫu", "P.101");
    }

    private void saveReturnsArgument() {
        when(notificationRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void dueReminders_onlyIncludeAppointmentsStartingWithinNext24Hours() {
        when(noticeRepository.findReminderCandidates(eq(NOW.toLocalDate()), eq(NOW.toLocalDate().plusDays(1)),
                anyCollection(), eq(PatientNotification.TYPE_REMINDER)))
                .thenReturn(List.of(
                        notice("past", NOW.minusHours(1), null),        // đã qua giờ khám
                        notice("today", NOW.plusHours(3), null),        // trong cửa sổ
                        notice("tomorrow", NOW.plusHours(23), null),    // trong cửa sổ
                        notice("edge", NOW.plusHours(24), null),        // đúng mốc 24h
                        notice("late", NOW.plusHours(25), null)));      // ngoài cửa sổ

        assertThat(service.findDueReminders())
                .extracting(AppointmentNotice::appointmentId)
                .containsExactly("today", "tomorrow", "edge");
    }

    @Test
    void reminder_withEmail_isPendingAndPublishesEmailEvent() {
        saveReturnsArgument();

        Optional<PatientNotification> created = service.createReminder(notice("a1", NOW.plusDays(1).withHour(8), "mau@example.com"));

        assertThat(created).isPresent();
        PatientNotification n = created.get();
        assertThat(n.getType()).isEqualTo(PatientNotification.TYPE_REMINDER);
        assertThat(n.getTitle()).isEqualTo("Nhắc lịch khám ngày mai lúc 08:00");
        assertThat(n.getMessage()).contains("LH-a1", "08:00 ngày 15/12/2026", "BS. Trần Thị Mẫu");
        assertThat(n.getEmailStatus()).isEqualTo(PatientNotification.EMAIL_PENDING);
        assertThat(n.isRead()).isFalse();

        ArgumentCaptor<PatientNotificationEmailEvent> event = ArgumentCaptor.forClass(PatientNotificationEmailEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().email()).isEqualTo("mau@example.com");
    }

    @Test
    void reminder_withoutEmail_isInAppOnly() {
        saveReturnsArgument();

        Optional<PatientNotification> created = service.createReminder(notice("a2", NOW.plusHours(4), null));

        assertThat(created).isPresent();
        assertThat(created.get().getTitle()).startsWith("Nhắc lịch khám hôm nay");
        assertThat(created.get().getEmailStatus()).isEqualTo(PatientNotification.EMAIL_SKIPPED);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void reminder_alreadySentForAppointment_isNotDuplicated() {
        when(notificationRepository.existsByAppointmentIdAndType("a3", PatientNotification.TYPE_REMINDER)).thenReturn(true);

        assertThat(service.createReminder(notice("a3", NOW.plusHours(5), "mau@example.com"))).isEmpty();
        verify(notificationRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void bookedNotification_forUnknownAppointment_isSkipped() {
        when(noticeRepository.findNotice("missing")).thenReturn(Optional.empty());

        assertThat(service.notifyAppointmentBooked("missing")).isEmpty();
        verify(notificationRepository, never()).saveAndFlush(any());
    }

    @Test
    void cancelledNotification_includesReason() {
        saveReturnsArgument();
        when(noticeRepository.findNotice("a4")).thenReturn(Optional.of(notice("a4", NOW.plusDays(3), null)));

        PatientNotification n = service.notifyAppointmentCancelled("a4", "Bận công tác").orElseThrow();

        assertThat(n.getType()).isEqualTo(PatientNotification.TYPE_CANCELLED);
        assertThat(n.getMessage()).contains("Lý do: Bận công tác.");
    }

    @Test
    void markRead_notificationOfAnotherPatient_isNotFound() {
        when(notificationRepository.findByIdAndPatientId("noti-b", "patient-a")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead("patient-a", "noti-b"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void markRead_setsReadTimeOnce() {
        PatientNotification n = new PatientNotification("patient-a", PatientNotification.TYPE_BOOKED, "t", "m", "a5");
        when(notificationRepository.findByIdAndPatientId("noti-a", "patient-a")).thenReturn(Optional.of(n));

        service.markRead("patient-a", "noti-a");
        Instant first = n.getReadAt();
        service.markRead("patient-a", "noti-a");

        assertThat(first).isEqualTo(NOW.atZone(ZONE).toInstant());
        assertThat(n.getReadAt()).isEqualTo(first);
    }

    @Test
    void scheduler_countsCreatedRemindersAndToleratesDuplicates() {
        PatientNotificationService mocked = mock(PatientNotificationService.class);
        AppointmentNotice ok = notice("ok", NOW.plusHours(2), null);
        AppointmentNotice dup = notice("dup", NOW.plusHours(3), null);
        AppointmentNotice skipped = notice("skip", NOW.plusHours(4), null);
        when(mocked.findDueReminders()).thenReturn(List.of(ok, dup, skipped));
        when(mocked.createReminder(ok)).thenReturn(Optional.of(
                new PatientNotification("patient-a", PatientNotification.TYPE_REMINDER, "t", "m", "ok")));
        when(mocked.createReminder(dup)).thenThrow(new DataIntegrityViolationException("uk_patient_notifications"));
        when(mocked.createReminder(skipped)).thenReturn(Optional.empty());

        assertThat(new AppointmentReminderScheduler(mocked).sendDueReminders()).isEqualTo(1);
        verify(mocked, times(3)).createReminder(any());
    }
}

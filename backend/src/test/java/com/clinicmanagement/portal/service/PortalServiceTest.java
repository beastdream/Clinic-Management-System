package com.clinicmanagement.portal.service;

import com.clinicmanagement.appointment.dto.AppointmentResponse;
import com.clinicmanagement.appointment.dto.CreateAppointmentRequest;
import com.clinicmanagement.appointment.service.AppointmentService;
import com.clinicmanagement.billing.service.InvoiceService;
import com.clinicmanagement.clinical.dto.DoctorPillarDtos.ServiceOrderDto;
import com.clinicmanagement.clinical.dto.EncounterResponse;
import com.clinicmanagement.clinical.service.ClinicalPrescriptionService;
import com.clinicmanagement.clinical.service.ClinicalServiceOrderService;
import com.clinicmanagement.clinical.service.EncounterService;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.notification.service.PatientNotificationService;
import com.clinicmanagement.patient.entity.PatientUserLink;
import com.clinicmanagement.patient.repository.PatientUserLinkRepository;
import com.clinicmanagement.patient.service.PatientService;
import com.clinicmanagement.portal.dto.PortalDtos.BookAppointmentRequest;
import com.clinicmanagement.portal.dto.PortalDtos.PortalServiceOrderResponse;
import com.clinicmanagement.security.UserPrincipal;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PortalServiceTest {

    private static final String USER_ID = "user-patient-a";
    private static final String PATIENT_A = "patient-a";
    private static final String PATIENT_B = "patient-b";

    @Mock PatientUserLinkRepository patientUserLinkRepository;
    @Mock StaffProfileRepository staffProfileRepository;
    @Mock PatientService patientService;
    @Mock AppointmentService appointmentService;
    @Mock EncounterService encounterService;
    @Mock ClinicalPrescriptionService prescriptionService;
    @Mock ClinicalServiceOrderService serviceOrderService;
    @Mock InvoiceService invoiceService;
    @Mock PatientNotificationService notificationService;

    @InjectMocks PortalService portalService;

    @BeforeEach
    void loginAsPatientA() {
        UserPrincipal principal = new UserPrincipal(USER_ID, "benhnhan_a", "x", "a@example.com", false, true, true,
                List.of(new SimpleGrantedAuthority("ROLE_PATIENT")), Set.of("ROLE_PATIENT"), Set.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void linkUserToPatientA() {
        PatientUserLink link = new PatientUserLink();
        link.setUserId(USER_ID);
        link.setPatientId(PATIENT_A);
        link.setStatus("ACTIVE");
        when(patientUserLinkRepository.findByUserId(USER_ID)).thenReturn(Optional.of(link));
    }

    private static AppointmentResponse appointment(String id, String patientId, LocalDateTime start, String status) {
        AppointmentResponse a = new AppointmentResponse();
        a.setId(id);
        a.setPatientId(patientId);
        a.setAppointmentDate(start.toLocalDate());
        a.setAppointmentTime(start.toLocalTime());
        a.setStatus(status);
        return a;
    }

    @Test
    void accountWithoutLinkedPatientRecord_isDenied() {
        when(patientUserLinkRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> portalService.getProfile())
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DATA_OWNERSHIP_VIOLATION);
        verifyNoInteractions(patientService);
    }

    @Test
    void cancellingAnotherPatientsAppointment_isDenied() {
        linkUserToPatientA();
        LocalDateTime start = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(2);
        when(appointmentService.getAppointmentById("apt-b"))
                .thenReturn(appointment("apt-b", PATIENT_B, start, "CONFIRMED"));

        assertThatThrownBy(() -> portalService.cancelAppointment("apt-b", "Bận việc đột xuất"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DATA_OWNERSHIP_VIOLATION);
        verify(appointmentService, never()).cancelAppointment(anyString(), anyString());
        verifyNoInteractions(notificationService);
    }

    @Test
    void cancellingLessThanTwoHoursBeforeAppointment_isRejected() {
        linkUserToPatientA();
        LocalDateTime start = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusMinutes(60);
        when(appointmentService.getAppointmentById("apt-a"))
                .thenReturn(appointment("apt-a", PATIENT_A, start, "CONFIRMED"));

        assertThatThrownBy(() -> portalService.cancelAppointment("apt-a", "Bận việc đột xuất"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
        verify(appointmentService, never()).cancelAppointment(anyString(), anyString());
    }

    @Test
    void booking_alwaysUsesPatientIdFromLoggedInAccount() {
        linkUserToPatientA();
        when(appointmentService.getAppointments(isNull(), isNull(), isNull(), eq(PATIENT_A), any()))
                .thenReturn(new PageImpl<>(List.of()));
        when(appointmentService.createAppointment(any())).thenAnswer(inv -> {
            CreateAppointmentRequest r = inv.getArgument(0);
            return appointment("new", r.getPatientId(), LocalDateTime.of(r.getAppointmentDate(), r.getAppointmentTime()), "CONFIRMED");
        });
        LocalDate nextMonday = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).with(TemporalAdjusters.next(DayOfWeek.MONDAY));

        portalService.bookAppointment(new BookAppointmentRequest(
                "spec-1", null, nextMonday, LocalTime.of(9, 0), "Đau họng, sốt nhẹ 2 ngày"));

        ArgumentCaptor<CreateAppointmentRequest> captor = ArgumentCaptor.forClass(CreateAppointmentRequest.class);
        verify(appointmentService).createAppointment(captor.capture());
        assertThat(captor.getValue().getPatientId()).isEqualTo(PATIENT_A);
        assertThat(captor.getValue().getAppointmentType()).isEqualTo("ONLINE_PORTAL");
        assertThat(captor.getValue().getShift()).isEqualTo("MORNING");
        verify(notificationService).notifyAppointmentBooked("new");
    }

    @Test
    void booking_succeedsEvenWhenNotificationFails() {
        linkUserToPatientA();
        when(appointmentService.getAppointments(isNull(), isNull(), isNull(), eq(PATIENT_A), any()))
                .thenReturn(new PageImpl<>(List.of()));
        when(appointmentService.createAppointment(any())).thenAnswer(inv -> {
            CreateAppointmentRequest r = inv.getArgument(0);
            return appointment("new", r.getPatientId(), LocalDateTime.of(r.getAppointmentDate(), r.getAppointmentTime()), "CONFIRMED");
        });
        when(notificationService.notifyAppointmentBooked("new")).thenThrow(new IllegalStateException("DB tạm thời lỗi"));
        LocalDate nextMonday = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).with(TemporalAdjusters.next(DayOfWeek.MONDAY));

        AppointmentResponse created = portalService.bookAppointment(new BookAppointmentRequest(
                "spec-1", null, nextMonday, LocalTime.of(9, 0), "Đau họng, sốt nhẹ 2 ngày"));

        assertThat(created.getId()).isEqualTo("new");
    }

    @Test
    void cancellingOwnAppointment_createsCancellationNotification() {
        linkUserToPatientA();
        LocalDateTime start = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(2);
        when(appointmentService.getAppointmentById("apt-a"))
                .thenReturn(appointment("apt-a", PATIENT_A, start, "CONFIRMED"));
        when(appointmentService.cancelAppointment(eq("apt-a"), anyString()))
                .thenReturn(appointment("apt-a", PATIENT_A, start, "CANCELLED"));

        portalService.cancelAppointment("apt-a", "Bận việc đột xuất");

        verify(notificationService).notifyAppointmentCancelled("apt-a", "Bận việc đột xuất");
    }

    @Test
    void booking_outsideWorkingHours_isRejected() {
        linkUserToPatientA();
        LocalDate nextMonday = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).with(TemporalAdjusters.next(DayOfWeek.MONDAY));

        assertThatThrownBy(() -> portalService.bookAppointment(new BookAppointmentRequest(
                "spec-1", null, nextMonday, LocalTime.of(19, 0), "Khám sức khỏe định kỳ")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
        verify(appointmentService, never()).createAppointment(any());
    }

    @Test
    void booking_whenAlreadyHasThreeUpcomingAppointments_isRejected() {
        linkUserToPatientA();
        LocalDateTime soon = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(3);
        when(appointmentService.getAppointments(isNull(), isNull(), isNull(), eq(PATIENT_A), any()))
                .thenReturn(new PageImpl<>(List.of(
                        appointment("1", PATIENT_A, soon, "CONFIRMED"),
                        appointment("2", PATIENT_A, soon.plusDays(1), "CONFIRMED"),
                        appointment("3", PATIENT_A, soon.plusDays(2), "PENDING"))));
        LocalDate nextMonday = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).with(TemporalAdjusters.next(DayOfWeek.MONDAY));

        assertThatThrownBy(() -> portalService.bookAppointment(new BookAppointmentRequest(
                "spec-1", null, nextMonday, LocalTime.of(10, 0), "Tái khám huyết áp")))
                .isInstanceOf(BusinessException.class);
        verify(appointmentService, never()).createAppointment(any());
    }

    // ==================== KẾT QUẢ CẬN LÂM SÀNG ====================

    private static EncounterResponse completedEncounter(String id, String patientId) {
        EncounterResponse e = new EncounterResponse();
        e.setId(id);
        e.setPatientId(patientId);
        e.setStatus("COMPLETED");
        return e;
    }

    private static ServiceOrderDto order(String id, String patientId, String status, String results, Instant createdAt) {
        return new ServiceOrderDto(id, "CD-" + id, "enc-a", patientId, "BN", "BN-001", "doc-1", "BS",
                "svc-1", "Xét nghiệm " + id, BigDecimal.valueOf(100000), "ROUTINE", null, status,
                results, results != null ? "Kết luận " + id : null, "doc-1",
                LocalDateTime.of(2026, 12, 1, 9, 0), createdAt);
    }

    @Test
    void serviceOrders_showResultsOnlyWhenCompleted_andSkipCancelledOrForeignOrders() {
        linkUserToPatientA();
        when(encounterService.getEncounterById(eq("enc-a"), eq(USER_ID), any()))
                .thenReturn(completedEncounter("enc-a", PATIENT_A));
        Instant t0 = Instant.parse("2026-12-01T01:00:00Z");
        when(serviceOrderService.getServiceOrdersByEncounterId("enc-a")).thenReturn(List.of(
                order("done", PATIENT_A, "COMPLETED", "Glucose 5.4 mmol/L", t0),
                order("pending", PATIENT_A, "PROCESSING", "Kết quả nháp chưa duyệt", t0.plusSeconds(60)),
                order("cancelled", PATIENT_A, "CANCELLED", null, t0.plusSeconds(120)),
                order("foreign", PATIENT_B, "COMPLETED", "Không được lộ", t0.plusSeconds(180))));

        List<PortalServiceOrderResponse> result = portalService.getEncounterServiceOrders("enc-a");

        assertThat(result).extracting(PortalServiceOrderResponse::id).containsExactly("done", "pending");
        assertThat(result.get(0).results()).isEqualTo("Glucose 5.4 mmol/L");
        assertThat(result.get(0).conclusion()).isEqualTo("Kết luận done");
        assertThat(result.get(1).results()).isNull();
        assertThat(result.get(1).conclusion()).isNull();
        assertThat(result.get(1).performedAt()).isNull();
    }

    @Test
    void serviceOrders_ofAnotherPatientsEncounter_areDenied() {
        linkUserToPatientA();
        when(encounterService.getEncounterById(eq("enc-b"), eq(USER_ID), any()))
                .thenThrow(new BusinessException(ErrorCode.DATA_OWNERSHIP_VIOLATION, "Không phải hồ sơ của bạn"));

        assertThatThrownBy(() -> portalService.getEncounterServiceOrders("enc-b"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DATA_OWNERSHIP_VIOLATION);
        verifyNoInteractions(serviceOrderService);
    }
}

package com.clinicmanagement.appointment.service;

import com.clinicmanagement.appointment.dto.AppointmentResponse;
import com.clinicmanagement.appointment.dto.ReceptionDtos.WalkInRequest;
import com.clinicmanagement.appointment.entity.Appointment;
import com.clinicmanagement.appointment.entity.PatientQueue;
import com.clinicmanagement.appointment.repository.AppointmentRepository;
import com.clinicmanagement.appointment.repository.PatientQueueRepository;
import com.clinicmanagement.audit.service.AuditTrailService;
import com.clinicmanagement.clinic.entity.Room;
import com.clinicmanagement.clinic.entity.Specialty;
import com.clinicmanagement.clinic.repository.RoomRepository;
import com.clinicmanagement.clinic.repository.SpecialtyRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.patient.repository.PatientRepository;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Kiểm thử nghiệp vụ Tiếp đón: check-in, cấp số thứ tự, tiếp nhận vãng lai, chuyển trạng thái lịch hẹn.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReceptionFlowTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-16T02:30:00Z"), AppointmentService.CLINIC_ZONE);

    @Mock AppointmentRepository appointmentRepository;
    @Mock PatientQueueRepository queueRepository;
    @Mock RoomRepository roomRepository;
    @Mock StaffProfileRepository staffProfileRepository;
    @Mock PatientRepository patientRepository;
    @Mock SpecialtyRepository specialtyRepository;
    @Mock AuditTrailService auditTrailService;
    @Mock com.clinicmanagement.common.sequence.CodeSequenceService codeSequenceService;

    ReceptionQueueService queueService;
    AppointmentService appointmentService;

    Room roomNoi;

    @BeforeEach
    void setUp() {
        when(codeSequenceService.nextCode(anyString(), anyInt(), any())).thenAnswer(inv -> inv.getArgument(0) + "001");
        queueService = new ReceptionQueueService(queueRepository, appointmentRepository, roomRepository,
                staffProfileRepository, patientRepository, specialtyRepository);
        appointmentService = new AppointmentService(appointmentRepository, patientRepository, staffProfileRepository,
                specialtyRepository, roomRepository, queueService, auditTrailService, codeSequenceService);
        appointmentService.setClock(FIXED_CLOCK);

        roomNoi = new Room();
        roomNoi.setId("room-noi");
        roomNoi.setClinicId("clinic-1");
        roomNoi.setSpecialtyId("spec-noi");
        roomNoi.setCode("P101_NOI");
        roomNoi.setName("Phòng Khám Nội 101");
        roomNoi.setRoomType("EXAM");
        roomNoi.setActive(true);

        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(queueRepository.save(any(PatientQueue.class))).thenAnswer(inv -> inv.getArgument(0));
        when(queueRepository.findFirstByAppointmentId(anyString())).thenReturn(Optional.empty());
        when(roomRepository.findBySpecialtyId("spec-noi")).thenReturn(List.of(roomNoi));
        when(roomRepository.findById("room-noi")).thenReturn(Optional.of(roomNoi));
    }

    private Appointment appointment(String status, LocalDate date) {
        Appointment apt = new Appointment();
        apt.setId("apt-1");
        apt.setAppointmentCode("LH-20261216-001");
        apt.setPatientId("pat-1");
        apt.setSpecialtyId("spec-noi");
        apt.setAppointmentDate(date);
        apt.setAppointmentTime(LocalTime.of(9, 0));
        apt.setStatus(status);
        return apt;
    }

    @Test
    void checkIn_assignsNextQueueNumberInRoom_andLocksRoom() {
        Appointment apt = appointment("CONFIRMED", TODAY);
        when(appointmentRepository.findById("apt-1")).thenReturn(Optional.of(apt));
        when(queueRepository.findMaxQueueNumber("room-noi", TODAY)).thenReturn(4);

        appointmentService.checkInAppointment("apt-1", "ELDERLY");

        assertThat(apt.getStatus()).isEqualTo("CHECKED_IN");
        assertThat(apt.getRoomId()).isEqualTo("room-noi");

        ArgumentCaptor<PatientQueue> captor = ArgumentCaptor.forClass(PatientQueue.class);
        verify(queueRepository).save(captor.capture());
        PatientQueue queue = captor.getValue();
        assertThat(queue.getQueueNumber()).isEqualTo(5);
        assertThat(queue.getRoomId()).isEqualTo("room-noi");
        assertThat(queue.getPriority()).isEqualTo("ELDERLY");
        assertThat(queue.getStatus()).isEqualTo("WAITING");

        // Khóa phòng phải xảy ra trước khi đọc số lớn nhất để hai quầy không cấp trùng số
        var inOrder = inOrder(queueRepository);
        inOrder.verify(queueRepository).lockRoomForQueue("room-noi");
        inOrder.verify(queueRepository).findMaxQueueNumber("room-noi", TODAY);
        verify(auditTrailService).record(eq("CHECK_IN_APPOINTMENT"), eq("appointments"), eq("apt-1"), any(), any());
    }

    @Test
    void checkIn_isIdempotent_whenAlreadyCheckedIn() {
        Appointment apt = appointment("CHECKED_IN", TODAY);
        PatientQueue existing = new PatientQueue();
        existing.setQueueNumber(3);
        existing.setRoomId("room-noi");
        when(appointmentRepository.findById("apt-1")).thenReturn(Optional.of(apt));
        when(queueRepository.findFirstByAppointmentId("apt-1")).thenReturn(Optional.of(existing));

        AppointmentResponse response = appointmentService.checkInAppointment("apt-1", null);

        assertThat(response.getQueueNumber()).isEqualTo(3);
        verify(queueRepository, never()).save(any());
        verify(auditTrailService, never()).record(eq("CHECK_IN_APPOINTMENT"), any(), any(), any(), any());
    }

    @Test
    void checkIn_rejectsAppointmentOfAnotherDay() {
        Appointment apt = appointment("CONFIRMED", TODAY.plusDays(1));
        when(appointmentRepository.findById("apt-1")).thenReturn(Optional.of(apt));

        assertThatThrownBy(() -> appointmentService.checkInAppointment("apt-1", null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.APPOINTMENT_NOT_TODAY);
        verify(queueRepository, never()).save(any());
    }

    @Test
    void checkIn_rejectsCancelledAndCompletedAppointments() {
        for (String status : List.of("CANCELLED", "COMPLETED", "IN_PROGRESS")) {
            Appointment apt = appointment(status, TODAY);
            when(appointmentRepository.findById("apt-1")).thenReturn(Optional.of(apt));

            assertThatThrownBy(() -> appointmentService.checkInAppointment("apt-1", null))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
        }
        verify(queueRepository, never()).save(any());
    }

    @Test
    void checkIn_failsClearly_whenSpecialtyHasNoExamRoom() {
        Appointment apt = appointment("CONFIRMED", TODAY);
        apt.setSpecialtyId("spec-khong-phong");
        when(appointmentRepository.findById("apt-1")).thenReturn(Optional.of(apt));
        when(roomRepository.findBySpecialtyId("spec-khong-phong")).thenReturn(List.of());

        assertThatThrownBy(() -> appointmentService.checkInAppointment("apt-1", null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NO_ROOM_FOR_QUEUE);
    }

    @Test
    void walkIn_createsTodayAppointment_checkedIn_withQueueNumber() {
        Patient patient = new Patient();
        patient.setId("pat-1");
        patient.setPatientCode("BN-2026-0001");
        patient.setFullName("Trần Quốc An");
        Specialty noi = new Specialty();
        noi.setId("spec-noi");
        noi.setName("Nội tổng quát");
        noi.setActive(true);

        when(patientRepository.findByIdAndDeletedAtIsNull("pat-1")).thenReturn(Optional.of(patient));
        when(specialtyRepository.findById("spec-noi")).thenReturn(Optional.of(noi));
        when(appointmentRepository.existsByPatientIdAndSpecialtyIdAndAppointmentDateAndStatusIn(
                eq("pat-1"), eq("spec-noi"), eq(TODAY), anyCollection())).thenReturn(false);
        when(appointmentRepository.existsByAppointmentCode(anyString())).thenReturn(false);
        when(queueRepository.findMaxQueueNumber("room-noi", TODAY)).thenReturn(0);

        appointmentService.receiveWalkIn(new WalkInRequest("pat-1", "spec-noi", null, "Sốt 2 ngày", "NORMAL"));

        ArgumentCaptor<Appointment> aptCaptor = ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository, atLeastOnce()).save(aptCaptor.capture());
        Appointment created = aptCaptor.getAllValues().get(0);
        assertThat(created.getAppointmentType()).isEqualTo("WALK_IN");
        assertThat(created.getStatus()).isEqualTo("CHECKED_IN");
        assertThat(created.getAppointmentDate()).isEqualTo(TODAY);

        ArgumentCaptor<PatientQueue> queueCaptor = ArgumentCaptor.forClass(PatientQueue.class);
        verify(queueRepository).save(queueCaptor.capture());
        assertThat(queueCaptor.getValue().getQueueNumber()).isEqualTo(1);
        verify(auditTrailService).record(eq("RECEIVE_WALK_IN"), any(), any(), any(), any());
    }

    @Test
    void walkIn_rejectsSecondNumberForSameSpecialtySameDay() {
        Patient patient = new Patient();
        patient.setId("pat-1");
        patient.setFullName("Trần Quốc An");
        Specialty noi = new Specialty();
        noi.setId("spec-noi");
        noi.setName("Nội tổng quát");
        noi.setActive(true);
        when(patientRepository.findByIdAndDeletedAtIsNull("pat-1")).thenReturn(Optional.of(patient));
        when(specialtyRepository.findById("spec-noi")).thenReturn(Optional.of(noi));
        when(appointmentRepository.existsByPatientIdAndSpecialtyIdAndAppointmentDateAndStatusIn(
                eq("pat-1"), eq("spec-noi"), eq(TODAY), anyCollection())).thenReturn(true);

        assertThatThrownBy(() -> appointmentService.receiveWalkIn(
                new WalkInRequest("pat-1", "spec-noi", null, null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CONFLICT);
        verify(queueRepository, never()).save(any());
    }

    @Test
    void cancel_rejectsAppointmentInConsultation_andAuditsCancellation() {
        Appointment inProgress = appointment("IN_PROGRESS", TODAY);
        when(appointmentRepository.findById("apt-1")).thenReturn(Optional.of(inProgress));
        assertThatThrownBy(() -> appointmentService.cancelAppointment("apt-1", "Bệnh nhân về"))
                .isInstanceOf(BusinessException.class);

        Appointment confirmed = appointment("CONFIRMED", TODAY);
        when(appointmentRepository.findById("apt-1")).thenReturn(Optional.of(confirmed));
        appointmentService.cancelAppointment("apt-1", "Bệnh nhân báo bận");
        assertThat(confirmed.getStatus()).isEqualTo("CANCELLED");
        verify(auditTrailService).record(eq("CANCEL_APPOINTMENT"), eq("appointments"), eq("apt-1"), any(), any());
    }

    @Test
    void queueStatus_followsAppointmentProgress() {
        assertThat(ReceptionQueueService.deriveStatus("CHECKED_IN", "WAITING")).isEqualTo("WAITING");
        assertThat(ReceptionQueueService.deriveStatus("IN_PROGRESS", "WAITING")).isEqualTo("IN_CONSULTATION");
        assertThat(ReceptionQueueService.deriveStatus("COMPLETED", "WAITING")).isEqualTo("COMPLETED");
        assertThat(ReceptionQueueService.deriveStatus("CANCELLED", "WAITING")).isEqualTo("SKIPPED");
        assertThat(ReceptionQueueService.normalizePriority("pregnant")).isEqualTo("PREGNANT");
        assertThat(ReceptionQueueService.normalizePriority("VIP")).isEqualTo("NORMAL");
    }
}

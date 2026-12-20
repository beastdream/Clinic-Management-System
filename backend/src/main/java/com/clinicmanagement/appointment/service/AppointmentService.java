package com.clinicmanagement.appointment.service;

import com.clinicmanagement.appointment.dto.AppointmentResponse;
import com.clinicmanagement.appointment.dto.CreateAppointmentRequest;
import com.clinicmanagement.appointment.dto.ReceptionDtos;
import com.clinicmanagement.appointment.entity.Appointment;
import com.clinicmanagement.appointment.entity.PatientQueue;
import com.clinicmanagement.appointment.repository.AppointmentRepository;
import com.clinicmanagement.audit.service.AuditTrailService;
import com.clinicmanagement.clinic.entity.Room;
import com.clinicmanagement.clinic.entity.Specialty;
import com.clinicmanagement.clinic.repository.RoomRepository;
import com.clinicmanagement.clinic.repository.SpecialtyRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.sequence.CodeSequenceService;
import com.clinicmanagement.notification.service.UserNotificationService;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.patient.repository.PatientRepository;
import com.clinicmanagement.patient.repository.PatientUserLinkRepository;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Service
public class AppointmentService {

    private static final Logger log = LoggerFactory.getLogger(AppointmentService.class);

    private final AppointmentRepository appointmentRepository;
    private final PatientRepository patientRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final SpecialtyRepository specialtyRepository;
    private final RoomRepository roomRepository;
    private final ReceptionQueueService queueService;
    private final AuditTrailService auditTrailService;
    private final CodeSequenceService codeSequenceService;

    /** Múi giờ nghiệp vụ của phòng khám (dùng để xác định "hôm nay" khi tiếp đón). */
    static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private Clock clock = Clock.system(CLINIC_ZONE);
    private UserNotificationService userNotificationService;
    private PatientUserLinkRepository patientUserLinkRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setNotificationDependencies(
            UserNotificationService userNotificationService,
            PatientUserLinkRepository patientUserLinkRepository
    ) {
        this.userNotificationService = userNotificationService;
        this.patientUserLinkRepository = patientUserLinkRepository;
    }

    public AppointmentService(AppointmentRepository appointmentRepository,
                              PatientRepository patientRepository,
                              StaffProfileRepository staffProfileRepository,
                              SpecialtyRepository specialtyRepository,
                              RoomRepository roomRepository,
                              ReceptionQueueService queueService,
                              AuditTrailService auditTrailService,
                              CodeSequenceService codeSequenceService) {
        this.codeSequenceService = codeSequenceService;
        this.appointmentRepository = appointmentRepository;
        this.patientRepository = patientRepository;
        this.staffProfileRepository = staffProfileRepository;
        this.specialtyRepository = specialtyRepository;
        this.roomRepository = roomRepository;
        this.queueService = queueService;
        this.auditTrailService = auditTrailService;
    }

    /** Chỉ dùng trong unit test để cố định "hôm nay". */
    void setClock(Clock clock) {
        this.clock = clock;
    }

    @Transactional
    public AppointmentResponse createAppointment(CreateAppointmentRequest request) {
        // 1. Kiểm tra khóa ngoại Bệnh nhân
        Patient patient = patientRepository.findById(request.getPatientId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PATIENT_NOT_FOUND));

        // 2. Kiểm tra khóa ngoại Chuyên khoa
        Specialty specialty = specialtyRepository.findById(request.getSpecialtyId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));

        // 3. Kiểm tra Bác sĩ nếu có chỉ định
        StaffProfile doctor = null;
        if (request.getDoctorId() != null && !request.getDoctorId().isBlank()) {
            doctor = staffProfileRepository.findById(request.getDoctorId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.DOCTOR_NOT_FOUND));

            // Kiểm tra trùng lịch hẹn với bác sĩ tại cùng ngày và giờ (chưa bị hủy)
            boolean isConflict = appointmentRepository.existsByDoctorIdAndAppointmentDateAndAppointmentTimeAndStatusNot(
                    doctor.getId(),
                    request.getAppointmentDate(),
                    request.getAppointmentTime(),
                    "CANCELLED"
            );
            if (isConflict) {
                log.warn("Xung đột lịch hẹn: Bác sĩ [{}] đã có lịch vào [{}] lúc [{}]",
                        doctor.getFullName(), request.getAppointmentDate(), request.getAppointmentTime());
                throw new BusinessException(
                        ErrorCode.APPOINTMENT_SLOT_CONFLICT,
                        "Bác sĩ " + doctor.getFullName() + " đã có lịch hẹn khám vào lúc " +
                                request.getAppointmentTime() + " ngày " + request.getAppointmentDate() +
                                ". Vui lòng chọn khung giờ hoặc bác sĩ khác."
                );
            }
        }

        // 4. Kiểm tra Phòng nếu có
        Room room = null;
        if (request.getRoomId() != null && !request.getRoomId().isBlank()) {
            room = roomRepository.findById(request.getRoomId()).orElse(null);
        } else if (doctor != null && doctor.getRoomId() != null) {
            room = roomRepository.findById(doctor.getRoomId()).orElse(null);
        }

        Appointment apt = new Appointment();
        apt.setAppointmentCode(generateAppointmentCode(request.getAppointmentDate()));
        apt.setPatientId(patient.getId());
        apt.setDoctorId(doctor != null ? doctor.getId() : null);
        apt.setSpecialtyId(specialty.getId());
        apt.setRoomId(room != null ? room.getId() : null);
        apt.setAppointmentDate(request.getAppointmentDate());
        apt.setAppointmentTime(request.getAppointmentTime());
        apt.setShift(request.getShift() != null ? request.getShift() : "MORNING");
        apt.setReason(request.getReason());
        apt.setAppointmentType(request.getAppointmentType() != null ? request.getAppointmentType() : "WALK_IN");
        apt.setStatus("CONFIRMED");

        Appointment saved = appointmentRepository.save(apt);
        log.info("Đặt lịch hẹn thành công: [{}] cho bệnh nhân [{}]", saved.getAppointmentCode(), patient.getFullName());
        auditTrailService.record("CREATE_APPOINTMENT", "appointments", saved.getId(), null, Map.of(
                "appointmentCode", saved.getAppointmentCode(),
                "patientCode", patient.getPatientCode(),
                "date", String.valueOf(saved.getAppointmentDate()),
                "time", String.valueOf(saved.getAppointmentTime()),
                "type", saved.getAppointmentType()));

        return enrichResponse(saved, patient, doctor, specialty, room);
    }

    /**
     * Tiếp đón (check-in) bệnh nhân đã đặt lịch và cấp số thứ tự hàng chờ.
     * Gọi lại cho lịch hẹn đã check-in sẽ trả về số thứ tự đã cấp, không cấp số mới.
     */
    @Transactional
    public AppointmentResponse checkInAppointment(String id, String priority) {
        appointmentRepository.lockAppointment(id);
        Appointment apt = appointmentRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPOINTMENT_NOT_FOUND));

        switch (apt.getStatus()) {
            case "CANCELLED" -> throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Không thể tiếp đón lịch hẹn đã bị hủy");
            case "COMPLETED" -> throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Lịch hẹn đã hoàn thành khám");
            case "IN_PROGRESS" -> throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Bệnh nhân đang được khám, không cần tiếp đón lại");
            case "NO_SHOW" -> throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Lịch hẹn đã được đánh dấu vắng mặt");
            default -> { }
        }
        if (!LocalDate.now(clock).equals(apt.getAppointmentDate())) {
            throw new BusinessException(ErrorCode.APPOINTMENT_NOT_TODAY,
                    "Lịch hẹn này vào ngày " + apt.getAppointmentDate() + ", chỉ tiếp đón được trong đúng ngày hẹn");
        }

        boolean alreadyCheckedIn = "CHECKED_IN".equals(apt.getStatus());
        queueService.lockRoomBeforeWrite(apt); // khóa phòng trước khi ghi để tránh deadlock khóa ngoại
        apt.setStatus("CHECKED_IN");
        Appointment saved = appointmentRepository.save(apt);
        PatientQueue queue = queueService.assignQueueNumber(saved, priority);

        if (!alreadyCheckedIn) {
            log.info("Tiếp đón lịch hẹn [{}] - cấp STT {}", saved.getAppointmentCode(), queue.getQueueNumber());
            auditTrailService.record("CHECK_IN_APPOINTMENT", "appointments", saved.getId(),
                    Map.of("status", "CONFIRMED"),
                    Map.of("status", "CHECKED_IN",
                            "queueNumber", queue.getQueueNumber(),
                            "roomId", queue.getRoomId(),
                            "priority", queue.getPriority()));
            notifyDoctorPatientCheckedIn(saved, queue);
        }
        return enrichResponse(saved);
    }

    /**
     * Tiếp nhận bệnh nhân vãng lai (đến quầy, chưa đặt lịch): tạo lượt đăng ký khám hôm nay,
     * check-in và cấp số thứ tự trong cùng một transaction.
     */
    @Transactional
    public AppointmentResponse receiveWalkIn(ReceptionDtos.WalkInRequest request) {
        appointmentRepository.lockPatientForReception(request.patientId());
        Patient patient = patientRepository.findByIdAndDeletedAtIsNull(request.patientId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PATIENT_NOT_FOUND));
        Specialty specialty = specialtyRepository.findById(request.specialtyId())
                .filter(Specialty::isActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy chuyên khoa đang hoạt động"));

        StaffProfile doctor = null;
        if (request.doctorId() != null && !request.doctorId().isBlank()) {
            doctor = staffProfileRepository.findById(request.doctorId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.DOCTOR_NOT_FOUND));
        }

        LocalDate today = LocalDate.now(clock);
        boolean alreadyWaiting = appointmentRepository
                .existsByPatientIdAndSpecialtyIdAndAppointmentDateAndStatusIn(
                        patient.getId(), specialty.getId(), today, List.of("CHECKED_IN", "IN_PROGRESS"));
        if (alreadyWaiting) {
            throw new BusinessException(ErrorCode.CONFLICT,
                    "Bệnh nhân " + patient.getFullName() + " đã có số thứ tự chuyên khoa " + specialty.getName() + " hôm nay");
        }

        LocalTime now = LocalTime.now(clock).withSecond(0).withNano(0);
        Appointment apt = new Appointment();
        apt.setAppointmentCode(generateAppointmentCode(today));
        apt.setPatientId(patient.getId());
        apt.setDoctorId(doctor != null ? doctor.getId() : null);
        apt.setSpecialtyId(specialty.getId());
        apt.setRoomId(doctor != null ? doctor.getRoomId() : null);
        apt.setAppointmentDate(today);
        apt.setAppointmentTime(now);
        apt.setShift(now.getHour() < 12 ? "MORNING" : (now.getHour() < 17 ? "AFTERNOON" : "EVENING"));
        apt.setReason(request.reason());
        apt.setAppointmentType("WALK_IN");
        apt.setStatus("CHECKED_IN");

        queueService.lockRoomBeforeWrite(apt); // khóa phòng trước khi INSERT lịch hẹn để tránh deadlock khóa ngoại
        Appointment saved = appointmentRepository.save(apt);
        PatientQueue queue = queueService.assignQueueNumber(saved, request.priority());

        log.info("Tiếp nhận vãng lai [{}] cho bệnh nhân [{}] - STT {}", saved.getAppointmentCode(),
                patient.getPatientCode(), queue.getQueueNumber());
        auditTrailService.record("RECEIVE_WALK_IN", "appointments", saved.getId(), null, Map.of(
                "appointmentCode", saved.getAppointmentCode(),
                "patientCode", patient.getPatientCode(),
                "specialty", specialty.getName(),
                "queueNumber", queue.getQueueNumber(),
                "priority", queue.getPriority()));
        notifyDoctorPatientCheckedIn(saved, queue);
        return enrichResponse(saved);
    }

    @Transactional
    public AppointmentResponse completeAppointment(String id) {
        Appointment apt = appointmentRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPOINTMENT_NOT_FOUND));

        if ("CANCELLED".equals(apt.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Không thể hoàn thành lịch hẹn đã bị hủy");
        }

        apt.setStatus("COMPLETED");
        Appointment saved = appointmentRepository.save(apt);
        log.info("Hoàn tất lượt khám cho lịch hẹn: [{}]", saved.getAppointmentCode());
        return enrichResponse(saved);
    }

    @Transactional
    public AppointmentResponse cancelAppointment(String id, String reason) {
        Appointment apt = appointmentRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPOINTMENT_NOT_FOUND));

        if ("COMPLETED".equals(apt.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Không thể hủy lịch hẹn đã hoàn thành khám");
        }

        if ("CANCELLED".equals(apt.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Lịch hẹn đã được hủy trước đó");
        }
        if ("IN_PROGRESS".equals(apt.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Bệnh nhân đang được khám, không thể hủy lịch hẹn");
        }

        String oldStatus = apt.getStatus();
        apt.setStatus("CANCELLED");
        apt.setCancellationReason(reason != null && !reason.isBlank() ? reason.trim() : "Hủy theo yêu cầu của bệnh nhân hoặc phòng khám");
        Appointment saved = appointmentRepository.save(apt);
        log.info("Hủy lịch hẹn thành công: [{}] - Lý do: {}", saved.getAppointmentCode(), saved.getCancellationReason());
        auditTrailService.record("CANCEL_APPOINTMENT", "appointments", saved.getId(),
                Map.of("status", oldStatus),
                Map.of("status", "CANCELLED", "reason", saved.getCancellationReason()));
        if (userNotificationService != null && patientUserLinkRepository != null
                && (reason == null || !reason.startsWith("[Bệnh nhân hủy qua Portal]"))) {
            patientUserLinkRepository.findByPatientId(saved.getPatientId()).ifPresent(link ->
                    userNotificationService.notifyUser(
                            link.getUserId(),
                            "APPOINTMENT_CANCELLED_BY_CLINIC",
                            UserNotificationService.SEVERITY_WARNING,
                            "Lịch hẹn đã bị hủy bởi phòng khám",
                            "Lịch khám " + saved.getAppointmentCode() + " đã được hủy. Lý do: " + saved.getCancellationReason(),
                            "/portal/appointments",
                            saved.getId()
                    ));
        }
        return enrichResponse(saved);
    }

    private void notifyDoctorPatientCheckedIn(Appointment saved, PatientQueue queue) {
        if (userNotificationService == null || saved.getDoctorId() == null) {
            return;
        }
        staffProfileRepository.findById(saved.getDoctorId()).ifPresent(doc -> {
            String patName = patientRepository.findByIdAndDeletedAtIsNull(saved.getPatientId())
                    .map(Patient::getFullName)
                    .orElse("Bệnh nhân");
            userNotificationService.notifyUser(
                    doc.getUserId(),
                    "PATIENT_CHECKED_IN",
                    UserNotificationService.SEVERITY_INFO,
                    "Bệnh nhân mới đã vào hàng chờ khám",
                    patName + " (STT " + queue.getQueueNumber() + ", mã " + saved.getAppointmentCode()
                            + ") đã tiếp đón tại quầy và đang chờ khám.",
                    "/clinical",
                    saved.getId()
            );
        });
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponse> getAppointments(String status, LocalDate date, String doctorId, String patientId, Pageable pageable) {
        Page<Appointment> page;
        if (date != null && patientId != null && !patientId.isBlank()) {
            page = appointmentRepository.findByPatientIdAndAppointmentDate(patientId, date, pageable);
        } else if (date != null && status != null && !status.isBlank()) {
            page = appointmentRepository.findByAppointmentDateAndStatus(date, status, pageable);
        } else if (date != null) {
            page = appointmentRepository.findByAppointmentDate(date, pageable);
        } else if (status != null && !status.isBlank()) {
            page = appointmentRepository.findByStatus(status, pageable);
        } else if (doctorId != null && !doctorId.isBlank()) {
            page = appointmentRepository.findByDoctorId(doctorId, pageable);
        } else if (patientId != null && !patientId.isBlank()) {
            page = appointmentRepository.findByPatientId(patientId, pageable);
        } else {
            page = appointmentRepository.findAll(pageable);
        }

        return page.map(this::enrichResponse);
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> getRecentAppointments() {
        return appointmentRepository.findAll().stream()
                .sorted((a, b) -> {
                    int c = b.getAppointmentDate().compareTo(a.getAppointmentDate());
                    if (c != 0) return c;
                    return b.getAppointmentTime().compareTo(a.getAppointmentTime());
                })
                .limit(50)
                .map(this::enrichResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AppointmentResponse getAppointmentById(String id) {
        Appointment apt = appointmentRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPOINTMENT_NOT_FOUND));
        return enrichResponse(apt);
    }

    private AppointmentResponse enrichResponse(Appointment apt) {
        Patient patient = patientRepository.findById(apt.getPatientId()).orElse(null);
        StaffProfile doctor = apt.getDoctorId() != null ? staffProfileRepository.findById(apt.getDoctorId()).orElse(null) : null;
        Specialty specialty = specialtyRepository.findById(apt.getSpecialtyId()).orElse(null);
        Room room = apt.getRoomId() != null ? roomRepository.findById(apt.getRoomId()).orElse(null) : null;

        return enrichResponse(apt, patient, doctor, specialty, room);
    }

    private AppointmentResponse enrichResponse(Appointment apt, Patient patient, StaffProfile doctor, Specialty specialty, Room room) {
        AppointmentResponse resp = AppointmentResponse.fromEntity(apt);
        if (patient != null) {
            resp.setPatientName(patient.getFullName());
            resp.setPatientPhone(patient.getPhone());
        }
        if (doctor != null) {
            resp.setDoctorName(doctor.getFullName());
        }
        if (specialty != null) {
            resp.setSpecialtyName(specialty.getName());
        }
        if (room != null) {
            resp.setRoomName(room.getName());
        }
        if (!"PENDING".equals(apt.getStatus()) && !"CONFIRMED".equals(apt.getStatus()) && apt.getId() != null) {
            queueService.findByAppointmentId(apt.getId()).ifPresent(q -> {
                resp.setQueueNumber(q.getQueueNumber());
                resp.setQueuePriority(q.getPriority());
            });
        }
        return resp;
    }

    /** Sinh mã lịch hẹn duy nhất LH-YYYYMMDD-XXX (bộ đếm theo ngày, an toàn khi tiếp đón đồng thời). */
    private String generateAppointmentCode(LocalDate date) {
        String prefix = "LH-" + date.format(DateTimeFormatter.ofPattern("yyyyMMdd")) + "-";
        return codeSequenceService.nextCode(prefix, 3, appointmentRepository::existsByAppointmentCode);
    }
}

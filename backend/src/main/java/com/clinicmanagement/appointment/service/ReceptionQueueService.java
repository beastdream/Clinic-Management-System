package com.clinicmanagement.appointment.service;

import com.clinicmanagement.appointment.dto.ReceptionDtos.QueueItemResponse;
import com.clinicmanagement.appointment.entity.Appointment;
import com.clinicmanagement.appointment.entity.PatientQueue;
import com.clinicmanagement.appointment.repository.AppointmentRepository;
import com.clinicmanagement.appointment.repository.PatientQueueRepository;
import com.clinicmanagement.clinic.entity.Room;
import com.clinicmanagement.clinic.entity.Specialty;
import com.clinicmanagement.clinic.repository.RoomRepository;
import com.clinicmanagement.clinic.repository.SpecialtyRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.patient.repository.PatientRepository;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Cấp số thứ tự (STT) và quản lý hàng chờ khám theo từng phòng, từng ngày.
 * STT tăng dần trong một phòng / một ngày, được tuần tự hóa bằng khóa bi quan trên dòng phòng khám.
 */
@Service
public class ReceptionQueueService {

    /** Thứ tự ưu tiên khi hiển thị cùng một phòng: cấp cứu > người cao tuổi / phụ nữ mang thai > thường. */
    private static final Map<String, Integer> PRIORITY_RANK = Map.of(
            "EMERGENCY", 0,
            "ELDERLY", 1,
            "PREGNANT", 1,
            "NORMAL", 2
    );

    private final PatientQueueRepository queueRepository;
    private final AppointmentRepository appointmentRepository;
    private final RoomRepository roomRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final PatientRepository patientRepository;
    private final SpecialtyRepository specialtyRepository;

    public ReceptionQueueService(PatientQueueRepository queueRepository,
                                 AppointmentRepository appointmentRepository,
                                 RoomRepository roomRepository,
                                 StaffProfileRepository staffProfileRepository,
                                 PatientRepository patientRepository,
                                 SpecialtyRepository specialtyRepository) {
        this.queueRepository = queueRepository;
        this.appointmentRepository = appointmentRepository;
        this.roomRepository = roomRepository;
        this.staffProfileRepository = staffProfileRepository;
        this.patientRepository = patientRepository;
        this.specialtyRepository = specialtyRepository;
    }

    /**
     * Cấp số thứ tự cho lịch hẹn vừa check-in. Gọi lại nhiều lần cho cùng lịch hẹn trả về số đã cấp (idempotent).
     * Bắt buộc chạy trong transaction của nghiệp vụ check-in.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public PatientQueue assignQueueNumber(Appointment apt, String priority) {
        Optional<PatientQueue> existing = queueRepository.findFirstByAppointmentId(apt.getId());
        if (existing.isPresent()) {
            return existing.get();
        }

        Room room = resolveRoom(apt);
        if (apt.getRoomId() == null) {
            // Gắn phòng cho lịch hẹn để bác sĩ / lượt khám dùng đúng phòng đã cấp số
            apt.setRoomId(room.getId());
            appointmentRepository.save(apt);
        }

        LocalDate queueDate = apt.getAppointmentDate();
        queueRepository.lockRoomForQueue(room.getId());
        int nextNumber = queueRepository.findMaxQueueNumber(room.getId(), queueDate) + 1;

        PatientQueue queue = new PatientQueue();
        queue.setClinicId(room.getClinicId());
        queue.setRoomId(room.getId());
        queue.setAppointmentId(apt.getId());
        queue.setPatientId(apt.getPatientId());
        queue.setQueueNumber(nextNumber);
        queue.setQueueDate(queueDate);
        queue.setPriority(normalizePriority(priority));
        queue.setStatus("WAITING");
        return queueRepository.save(queue);
    }

    /**
     * Khóa dòng phòng sẽ cấp số TRƯỚC khi ghi lịch hẹn. Nếu ghi lịch hẹn trước, khóa ngoại room_id khiến InnoDB đặt
     * khóa chia sẻ lên dòng phòng; hai quầy cùng giữ khóa chia sẻ rồi cùng xin FOR UPDATE -> deadlock (lỗi 1213).
     * Gọi trong transaction check-in / tiếp nhận vãng lai, trước mọi lệnh ghi.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockRoomBeforeWrite(Appointment apt) {
        queueRepository.lockRoomForQueue(resolveRoom(apt).getId());
    }

    /**
     * Chọn phòng để cấp số: phòng ghi trên lịch hẹn → phòng của bác sĩ → phòng khám (EXAM) đang hoạt động của chuyên khoa.
     */
    Room resolveRoom(Appointment apt) {
        if (apt.getRoomId() != null) {
            Optional<Room> room = roomRepository.findById(apt.getRoomId());
            if (room.isPresent()) {
                return room.get();
            }
        }
        if (apt.getDoctorId() != null) {
            Optional<Room> doctorRoom = staffProfileRepository.findById(apt.getDoctorId())
                    .map(StaffProfile::getRoomId)
                    .flatMap(roomRepository::findById);
            if (doctorRoom.isPresent()) {
                return doctorRoom.get();
            }
        }
        return roomRepository.findBySpecialtyId(apt.getSpecialtyId()).stream()
                .filter(Room::isActive)
                .filter(r -> "EXAM".equalsIgnoreCase(r.getRoomType()))
                .min(Comparator.comparing(Room::getCode))
                .orElseThrow(() -> new BusinessException(ErrorCode.NO_ROOM_FOR_QUEUE));
    }

    /** Hàng chờ của một ngày, sắp theo phòng → mức ưu tiên → số thứ tự. */
    @Transactional(readOnly = true)
    public List<QueueItemResponse> getQueue(LocalDate date) {
        return queueRepository.findByQueueDateOrderByRoomIdAscQueueNumberAsc(date).stream()
                .map(this::toResponse)
                .sorted(Comparator
                        .comparing((QueueItemResponse q) -> q.roomName() == null ? "" : q.roomName())
                        .thenComparing(q -> PRIORITY_RANK.getOrDefault(q.priority(), 2))
                        .thenComparingInt(QueueItemResponse::queueNumber))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<PatientQueue> findByAppointmentId(String appointmentId) {
        return queueRepository.findFirstByAppointmentId(appointmentId);
    }

    /**
     * Trạng thái hàng chờ được suy ra từ trạng thái lịch hẹn, nên luôn khớp với tiến độ bên bác sĩ
     * mà không cần đồng bộ hai nơi.
     */
    static String deriveStatus(String appointmentStatus, String queueStatus) {
        if (appointmentStatus == null) {
            return queueStatus;
        }
        return switch (appointmentStatus) {
            case "CHECKED_IN" -> "WAITING";
            case "IN_PROGRESS" -> "IN_CONSULTATION";
            case "COMPLETED" -> "COMPLETED";
            case "CANCELLED", "NO_SHOW" -> "SKIPPED";
            default -> queueStatus;
        };
    }

    static String normalizePriority(String priority) {
        if (priority == null || priority.isBlank()) {
            return "NORMAL";
        }
        String p = priority.trim().toUpperCase();
        return PRIORITY_RANK.containsKey(p) ? p : "NORMAL";
    }

    private QueueItemResponse toResponse(PatientQueue q) {
        Appointment apt = q.getAppointmentId() != null
                ? appointmentRepository.findById(q.getAppointmentId()).orElse(null) : null;
        Patient patient = patientRepository.findById(q.getPatientId()).orElse(null);
        Room room = roomRepository.findById(q.getRoomId()).orElse(null);
        String doctorName = apt != null && apt.getDoctorId() != null
                ? staffProfileRepository.findById(apt.getDoctorId()).map(StaffProfile::getFullName).orElse(null) : null;
        String specialtyName = apt != null
                ? specialtyRepository.findById(apt.getSpecialtyId()).map(Specialty::getName).orElse(null) : null;

        return new QueueItemResponse(
                q.getId(),
                q.getQueueNumber(),
                q.getQueueDate(),
                q.getPriority(),
                deriveStatus(apt != null ? apt.getStatus() : null, q.getStatus()),
                q.getPatientId(),
                patient != null ? patient.getPatientCode() : null,
                patient != null ? patient.getFullName() : null,
                patient != null ? patient.getPhone() : null,
                patient != null ? patient.getDateOfBirth() : null,
                q.getAppointmentId(),
                apt != null ? apt.getAppointmentCode() : null,
                apt != null ? apt.getAppointmentType() : null,
                specialtyName,
                doctorName,
                q.getRoomId(),
                room != null ? room.getName() : null,
                q.getCreatedAt()
        );
    }
}

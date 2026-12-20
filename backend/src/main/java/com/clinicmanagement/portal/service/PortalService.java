package com.clinicmanagement.portal.service;

import com.clinicmanagement.appointment.dto.AppointmentResponse;
import com.clinicmanagement.appointment.dto.CreateAppointmentRequest;
import com.clinicmanagement.appointment.service.AppointmentService;
import com.clinicmanagement.billing.dto.InvoiceResponse;
import com.clinicmanagement.billing.service.InvoiceService;
import com.clinicmanagement.clinical.dto.DoctorPillarDtos.PrescriptionDto;
import com.clinicmanagement.clinical.dto.EncounterResponse;
import com.clinicmanagement.clinical.dto.DoctorPillarDtos.ServiceOrderDto;
import com.clinicmanagement.clinical.service.ClinicalPrescriptionService;
import com.clinicmanagement.clinical.service.ClinicalServiceOrderService;
import com.clinicmanagement.clinical.service.EncounterService;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.notification.entity.PatientNotification;
import com.clinicmanagement.notification.service.PatientNotificationService;
import com.clinicmanagement.notification.service.UserNotificationService;
import com.clinicmanagement.patient.dto.PatientResponse;
import com.clinicmanagement.patient.dto.UpdatePatientRequest;
import com.clinicmanagement.patient.entity.PatientUserLink;
import com.clinicmanagement.patient.repository.PatientUserLinkRepository;
import com.clinicmanagement.patient.service.PatientService;
import com.clinicmanagement.portal.dto.PortalDtos.BookAppointmentRequest;
import com.clinicmanagement.portal.dto.PortalDtos.PortalNotificationResponse;
import com.clinicmanagement.portal.dto.PortalDtos.PortalServiceOrderResponse;
import com.clinicmanagement.portal.dto.PortalDtos.PortalSummaryResponse;
import com.clinicmanagement.portal.dto.PortalDtos.ProfileUpdateRequest;
import com.clinicmanagement.security.SecurityContextHelper;
import com.clinicmanagement.security.UserPrincipal;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.*;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Cổng thông tin Bệnh nhân.
 * <p>
 * Nguyên tắc bảo mật: mã bệnh nhân (patientId) LUÔN được suy ra từ tài khoản đăng nhập thông qua
 * bảng patient_user_links, tuyệt đối không nhận từ tham số client. Mọi truy vấn dữ liệu đều đi qua
 * service của module sở hữu dữ liệu (patient, appointment, clinical, billing).
 */
@Service
public class PortalService {

    private static final Logger log = LoggerFactory.getLogger(PortalService.class);
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    static final LocalTime OPENING_TIME = LocalTime.of(7, 0);
    static final LocalTime LAST_SLOT_TIME = LocalTime.of(16, 30);
    static final int MAX_BOOKING_DAYS_AHEAD = 60;
    static final int MAX_ACTIVE_BOOKINGS = 3;
    static final Duration MIN_CANCEL_NOTICE = Duration.ofHours(2);
    static final Duration MIN_BOOKING_NOTICE = Duration.ofHours(1);

    private static final Set<String> UPCOMING_STATUSES = Set.of("PENDING", "CONFIRMED", "CHECKED_IN");
    private static final Set<String> CANCELLABLE_STATUSES = Set.of("PENDING", "CONFIRMED");
    private static final String SERVICE_ORDER_COMPLETED = "COMPLETED";
    private static final String SERVICE_ORDER_CANCELLED = "CANCELLED";

    private final PatientUserLinkRepository patientUserLinkRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final PatientService patientService;
    private final AppointmentService appointmentService;
    private final EncounterService encounterService;
    private final ClinicalPrescriptionService prescriptionService;
    private final ClinicalServiceOrderService serviceOrderService;
    private final InvoiceService invoiceService;
    private final PatientNotificationService notificationService;
    private final Clock clock;
    private UserNotificationService userNotificationService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setUserNotificationService(UserNotificationService userNotificationService) {
        this.userNotificationService = userNotificationService;
    }

    public PortalService(PatientUserLinkRepository patientUserLinkRepository,
                         StaffProfileRepository staffProfileRepository,
                         PatientService patientService,
                         AppointmentService appointmentService,
                         EncounterService encounterService,
                         ClinicalPrescriptionService prescriptionService,
                         ClinicalServiceOrderService serviceOrderService,
                         InvoiceService invoiceService,
                         PatientNotificationService notificationService) {
        this.patientUserLinkRepository = patientUserLinkRepository;
        this.staffProfileRepository = staffProfileRepository;
        this.patientService = patientService;
        this.appointmentService = appointmentService;
        this.encounterService = encounterService;
        this.prescriptionService = prescriptionService;
        this.serviceOrderService = serviceOrderService;
        this.invoiceService = invoiceService;
        this.notificationService = notificationService;
        this.clock = Clock.system(CLINIC_ZONE);
    }

    // ==================== DANH TÍNH ====================

    private UserPrincipal currentUser() {
        return SecurityContextHelper.getCurrentUser()
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }

    /** Hồ sơ bệnh nhân gắn với tài khoản đang đăng nhập. */
    public String currentPatientId() {
        String userId = currentUser().getId();
        return patientUserLinkRepository.findByUserId(userId)
                .filter(link -> "ACTIVE".equalsIgnoreCase(link.getStatus()))
                .map(PatientUserLink::getPatientId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DATA_OWNERSHIP_VIOLATION,
                        "Tài khoản của bạn chưa được liên kết với hồ sơ bệnh nhân. Vui lòng liên hệ quầy tiếp đón"));
    }

    // ==================== HỒ SƠ CÁ NHÂN ====================

    public PatientResponse getProfile() {
        return patientService.getPatientById(currentPatientId());
    }

    public PatientResponse updateProfile(ProfileUpdateRequest request) {
        String patientId = currentPatientId();
        PatientResponse current = patientService.getPatientById(patientId);

        // Giữ nguyên các trường hành chính / y tế, chỉ thay thông tin liên lạc
        UpdatePatientRequest update = new UpdatePatientRequest();
        update.setFullName(current.getFullName());
        update.setDateOfBirth(current.getDateOfBirth());
        update.setGender(current.getGender());
        update.setIdentityCardNo(current.getIdentityCardNo());
        update.setBloodType(current.getBloodType());
        update.setAllergies(current.getAllergies());
        update.setMedicalHistorySummary(current.getMedicalHistorySummary());
        update.setStatus(current.getStatus());

        update.setPhone(request.phone().trim());
        update.setEmail(blankToNull(request.email()));
        update.setAddress(blankToNull(request.address()));
        update.setEmergencyContactName(blankToNull(request.emergencyContactName()));
        update.setEmergencyContactPhone(blankToNull(request.emergencyContactPhone()));

        PatientResponse updated = patientService.updatePatient(patientId, update);
        log.info("Bệnh nhân [{}] tự cập nhật thông tin liên lạc qua Portal", updated.getPatientCode());
        return updated;
    }

    // ==================== LỊCH HẸN ====================

    public List<AppointmentResponse> getAppointments() {
        Pageable pageable = PageRequest.of(0, 100,
                Sort.by(Sort.Direction.DESC, "appointmentDate").and(Sort.by(Sort.Direction.DESC, "appointmentTime")));
        // Chỉ truyền patientId: AppointmentService ưu tiên các bộ lọc khác trước patientId
        return appointmentService.getAppointments(null, null, null, currentPatientId(), pageable).getContent();
    }

    public AppointmentResponse bookAppointment(BookAppointmentRequest request) {
        String patientId = currentPatientId();
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate date = request.appointmentDate();
        LocalTime time = request.appointmentTime().withSecond(0).withNano(0);

        if (date.isBefore(now.toLocalDate()) || date.isAfter(now.toLocalDate().plusDays(MAX_BOOKING_DAYS_AHEAD))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "Chỉ được đặt lịch trong vòng " + MAX_BOOKING_DAYS_AHEAD + " ngày tới");
        }
        if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Phòng khám không nhận lịch hẹn trực tuyến vào Chủ nhật");
        }
        if (time.isBefore(OPENING_TIME) || time.isAfter(LAST_SLOT_TIME) || time.getMinute() % 15 != 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "Giờ khám phải trong khoảng 07:00 - 16:30 và theo khung 15 phút");
        }
        if (LocalDateTime.of(date, time).isBefore(now.plus(MIN_BOOKING_NOTICE))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Vui lòng đặt lịch trước giờ khám ít nhất 1 giờ");
        }

        long activeBookings = getAppointments().stream()
                .filter(a -> UPCOMING_STATUSES.contains(a.getStatus()))
                .filter(a -> !a.getAppointmentDate().isBefore(now.toLocalDate()))
                .count();
        if (activeBookings >= MAX_ACTIVE_BOOKINGS) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "Bạn đang có " + activeBookings + " lịch hẹn chưa khám. Vui lòng hoàn tất hoặc hủy bớt trước khi đặt thêm");
        }

        String doctorId = blankToNull(request.doctorId());
        if (doctorId != null) {
            StaffProfile doctor = staffProfileRepository.findById(doctorId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.DOCTOR_NOT_FOUND));
            if (!request.specialtyId().equals(doctor.getSpecialtyId())) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST, "Bác sĩ đã chọn không thuộc chuyên khoa này");
            }
        }

        CreateAppointmentRequest create = new CreateAppointmentRequest();
        create.setPatientId(patientId);
        create.setSpecialtyId(request.specialtyId());
        create.setDoctorId(doctorId);
        create.setAppointmentDate(date);
        create.setAppointmentTime(time);
        create.setShift(time.isBefore(LocalTime.NOON) ? "MORNING" : "AFTERNOON");
        create.setReason(request.reason().trim());
        create.setAppointmentType("ONLINE_PORTAL");

        AppointmentResponse created = appointmentService.createAppointment(create);
        log.info("Bệnh nhân đặt lịch trực tuyến thành công: [{}]", created.getAppointmentCode());
        try {
            notificationService.notifyAppointmentBooked(created.getId());
        } catch (RuntimeException ex) {
            // Lịch hẹn đã được lưu: lỗi gửi thông báo không được làm hỏng thao tác đặt lịch
            log.warn("Không tạo được thông báo đặt lịch [{}]: {}", created.getAppointmentCode(), ex.getMessage());
        }
        if (userNotificationService != null) {
            String patName = created.getPatientName() != null ? created.getPatientName() : "Bệnh nhân";
            String specName = created.getSpecialtyName() != null ? " — " + created.getSpecialtyName() : "";
            String dateStr = created.getAppointmentDate() != null
                    ? created.getAppointmentDate().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    : "";
            String timeStr = created.getAppointmentTime() != null
                    ? created.getAppointmentTime().toString().substring(0, Math.min(5, created.getAppointmentTime().toString().length()))
                    : "";
            userNotificationService.notifyRole(
                    "ROLE_RECEPTIONIST",
                    "PORTAL_APPOINTMENT_BOOKED",
                    UserNotificationService.SEVERITY_INFO,
                    "Lịch hẹn trực tuyến mới từ bệnh nhân",
                    patName + " vừa đặt lịch " + created.getAppointmentCode()
                            + " lúc " + timeStr + " ngày " + dateStr + specName + ".",
                    "/appointments",
                    created.getId()
            );
        }
        return created;
    }

    public AppointmentResponse cancelAppointment(String appointmentId, String reason) {
        String patientId = currentPatientId();
        AppointmentResponse appointment = appointmentService.getAppointmentById(appointmentId);
        if (!patientId.equals(appointment.getPatientId())) {
            throw new BusinessException(ErrorCode.DATA_OWNERSHIP_VIOLATION, "Bạn chỉ được hủy lịch hẹn của chính mình");
        }
        if (!CANCELLABLE_STATUSES.contains(appointment.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Lịch hẹn đã tiếp đón, đã khám hoặc đã hủy - không thể hủy trực tuyến");
        }
        LocalDateTime start = LocalDateTime.of(appointment.getAppointmentDate(), appointment.getAppointmentTime());
        if (start.isBefore(LocalDateTime.now(clock).plus(MIN_CANCEL_NOTICE))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "Chỉ được hủy lịch trước giờ hẹn ít nhất 2 giờ. Vui lòng gọi điện cho phòng khám để được hỗ trợ");
        }
        AppointmentResponse cancelled = appointmentService.cancelAppointment(appointmentId,
                "[Bệnh nhân hủy qua Portal] " + reason.trim());
        try {
            notificationService.notifyAppointmentCancelled(appointmentId, reason);
        } catch (RuntimeException ex) {
            log.warn("Không tạo được thông báo hủy lịch [{}]: {}", appointment.getAppointmentCode(), ex.getMessage());
        }
        if (userNotificationService != null) {
            String patName = appointment.getPatientName() != null ? appointment.getPatientName() : "Bệnh nhân";
            userNotificationService.notifyRole(
                    "ROLE_RECEPTIONIST",
                    "PORTAL_APPOINTMENT_CANCELLED",
                    UserNotificationService.SEVERITY_WARNING,
                    "Bệnh nhân vừa hủy lịch hẹn",
                    patName + " đã hủy lịch " + appointment.getAppointmentCode()
                            + ". Lý do: " + reason.trim(),
                    "/appointments",
                    appointmentId
            );
        }
        return cancelled;
    }

    // ==================== THÔNG BÁO ====================

    public PageResponse<PortalNotificationResponse> getNotifications(boolean unreadOnly, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(notificationService.list(currentPatientId(), unreadOnly, pageable)
                .map(PortalService::toNotificationResponse));
    }

    public long getUnreadNotificationCount() {
        return notificationService.unreadCount(currentPatientId());
    }

    public PortalNotificationResponse markNotificationRead(String notificationId) {
        return toNotificationResponse(notificationService.markRead(currentPatientId(), notificationId));
    }

    public int markAllNotificationsRead() {
        return notificationService.markAllRead(currentPatientId());
    }

    private static PortalNotificationResponse toNotificationResponse(PatientNotification n) {
        return new PortalNotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getMessage(),
                n.getAppointmentId(), n.isRead(), n.getCreatedAt());
    }

    // ==================== HỒ SƠ KHÁM BỆNH ====================

    /** Chỉ hiển thị lượt khám đã hoàn tất (bệnh án đã được bác sĩ khóa). */
    public List<EncounterResponse> getEncounters() {
        UserPrincipal user = currentUser();
        return encounterService.getPatientHistory(currentPatientId(), user.getId(), user.getRoles()).stream()
                .filter(e -> "COMPLETED".equals(e.getStatus()))
                .toList();
    }

    public EncounterResponse getEncounter(String encounterId) {
        UserPrincipal user = currentUser();
        currentPatientId(); // bảo đảm tài khoản đã liên kết hồ sơ
        // EncounterService tự kiểm tra quyền sở hữu với ROLE_PATIENT
        EncounterResponse encounter = encounterService.getEncounterById(encounterId, user.getId(), user.getRoles());
        if (!"COMPLETED".equals(encounter.getStatus())) {
            throw new BusinessException(ErrorCode.ENCOUNTER_NOT_FOUND, "Bệnh án đang được bác sĩ hoàn thiện, vui lòng xem lại sau");
        }
        return encounter;
    }

    // ==================== KẾT QUẢ CẬN LÂM SÀNG ====================

    /**
     * Chỉ định cận lâm sàng của một lượt khám đã hoàn tất thuộc về bệnh nhân đang đăng nhập.
     * Bỏ qua chỉ định đã hủy; chỉ trả kết quả/kết luận khi chỉ định đã có kết quả.
     */
    public List<PortalServiceOrderResponse> getEncounterServiceOrders(String encounterId) {
        String patientId = currentPatientId();
        getEncounter(encounterId); // kiểm tra quyền sở hữu + lượt khám đã hoàn tất
        return serviceOrderService.getServiceOrdersByEncounterId(encounterId).stream()
                .filter(o -> patientId.equals(o.patientId()))
                .filter(o -> !SERVICE_ORDER_CANCELLED.equals(o.status()))
                .sorted(Comparator.comparing(ServiceOrderDto::createdAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(o -> {
                    boolean done = SERVICE_ORDER_COMPLETED.equals(o.status());
                    return new PortalServiceOrderResponse(o.id(), o.orderCode(), o.serviceName(), o.priority(),
                            o.status(), done ? o.results() : null, done ? o.conclusion() : null,
                            done ? o.performedAt() : null, o.createdAt());
                })
                .toList();
    }

    // ==================== ĐƠN THUỐC ====================

    /** Đơn thuốc của các lượt khám đã hoàn tất. */
    public List<PrescriptionDto> getPrescriptions() {
        Set<String> completedEncounterIds = getEncounters().stream()
                .map(EncounterResponse::getId)
                .collect(Collectors.toSet());
        return prescriptionService.getPastPrescriptionsByPatientId(currentPatientId()).stream()
                .filter(p -> completedEncounterIds.contains(p.encounterId()))
                .sorted(Comparator.comparing(PrescriptionDto::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    // ==================== HÓA ĐƠN ====================

    public PageResponse<InvoiceResponse> getInvoices(String status, int page, int size) {
        UserPrincipal user = currentUser();
        String patientId = currentPatientId();
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return invoiceService.searchInvoices(patientId, blankToNull(status), null, null, null, pageable,
                user.getId(), user.getRoles());
    }

    public InvoiceResponse getInvoice(String invoiceId) {
        UserPrincipal user = currentUser();
        currentPatientId();
        // InvoiceService tự kiểm tra quyền sở hữu với ROLE_PATIENT
        return invoiceService.getInvoiceById(invoiceId, user.getId(), user.getRoles());
    }

    // ==================== TỔNG QUAN ====================

    public PortalSummaryResponse getSummary() {
        PatientResponse profile = getProfile();
        LocalDateTime now = LocalDateTime.now(clock);

        List<AppointmentResponse> upcoming = getAppointments().stream()
                .filter(a -> UPCOMING_STATUSES.contains(a.getStatus()))
                .filter(a -> !LocalDateTime.of(a.getAppointmentDate(), a.getAppointmentTime()).isBefore(now.minusHours(2)))
                .sorted(Comparator.comparing(AppointmentResponse::getAppointmentDate)
                        .thenComparing(AppointmentResponse::getAppointmentTime))
                .toList();

        List<EncounterResponse> encounters = getEncounters();
        long activePrescriptions = getPrescriptions().stream().filter(p -> "ACTIVE".equals(p.status())).count();

        List<InvoiceResponse> unpaid = getInvoices("UNPAID", 0, 50).getItems();
        BigDecimal unpaidAmount = unpaid.stream()
                .map(i -> nz(i.getTotalAmount()).subtract(nz(i.getPaidAmount())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new PortalSummaryResponse(
                profile,
                upcoming.size(),
                upcoming.isEmpty() ? null : upcoming.get(0),
                encounters.size(),
                activePrescriptions,
                unpaid.size(),
                unpaidAmount
        );
    }

    private static BigDecimal nz(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

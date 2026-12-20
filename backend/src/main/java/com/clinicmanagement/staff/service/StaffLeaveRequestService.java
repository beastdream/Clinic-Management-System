package com.clinicmanagement.staff.service;

import com.clinicmanagement.audit.service.AuditTrailService;
import com.clinicmanagement.clinic.entity.Room;
import com.clinicmanagement.clinic.entity.Specialty;
import com.clinicmanagement.clinic.repository.RoomRepository;
import com.clinicmanagement.clinic.repository.SpecialtyRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.common.sequence.CodeSequenceService;
import com.clinicmanagement.notification.service.UserNotificationService;
import com.clinicmanagement.staff.dto.LeaveRequestDtos.*;
import com.clinicmanagement.staff.entity.StaffLeaveRequest;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffLeaveRequestRepository;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import com.clinicmanagement.user.entity.Role;
import com.clinicmanagement.user.entity.User;
import com.clinicmanagement.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class StaffLeaveRequestService {

    private static final Logger log = LoggerFactory.getLogger(StaffLeaveRequestService.class);
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_LEAVE_DAYS = 60;

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    public static final Set<String> VALID_LEAVE_TYPES = Set.of(
            "ANNUAL_LEAVE",
            "SICK_LEAVE",
            "PERSONAL_LEAVE",
            "MATERNITY_LEAVE",
            "UNPAID_LEAVE"
    );

    private final StaffLeaveRequestRepository leaveRequestRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final UserRepository userRepository;
    private final SpecialtyRepository specialtyRepository;
    private final RoomRepository roomRepository;
    private final CodeSequenceService codeSequenceService;
    private final AuditTrailService auditTrailService;
    private final UserNotificationService userNotificationService;
    private final Clock clock;

    private static final DateTimeFormatter VN_DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Autowired
    public StaffLeaveRequestService(
            StaffLeaveRequestRepository leaveRequestRepository,
            StaffProfileRepository staffProfileRepository,
            UserRepository userRepository,
            SpecialtyRepository specialtyRepository,
            RoomRepository roomRepository,
            CodeSequenceService codeSequenceService,
            AuditTrailService auditTrailService,
            UserNotificationService userNotificationService
    ) {
        this(leaveRequestRepository, staffProfileRepository, userRepository, specialtyRepository,
                roomRepository, codeSequenceService, auditTrailService, userNotificationService, Clock.system(CLINIC_ZONE));
    }

    StaffLeaveRequestService(
            StaffLeaveRequestRepository leaveRequestRepository,
            StaffProfileRepository staffProfileRepository,
            UserRepository userRepository,
            SpecialtyRepository specialtyRepository,
            RoomRepository roomRepository,
            CodeSequenceService codeSequenceService,
            AuditTrailService auditTrailService,
            UserNotificationService userNotificationService,
            Clock clock
    ) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.staffProfileRepository = staffProfileRepository;
        this.userRepository = userRepository;
        this.specialtyRepository = specialtyRepository;
        this.roomRepository = roomRepository;
        this.codeSequenceService = codeSequenceService;
        this.auditTrailService = auditTrailService;
        this.userNotificationService = userNotificationService;
        this.clock = clock;
    }

    @Transactional
    public LeaveRequestResponse createLeaveRequest(CreateLeaveRequest request, String currentUserId) {
        StaffProfile staff = staffProfileRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.NOT_FOUND,
                        "Không tìm thấy hồ sơ nhân sự gắn với tài khoản hiện tại"));

        if ("TERMINATED".equalsIgnoreCase(staff.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Nhân sự đã thôi việc, không thể gửi đơn xin nghỉ phép");
        }

        String leaveType = request.leaveType() != null ? request.leaveType().trim().toUpperCase() : "";
        if (!VALID_LEAVE_TYPES.contains(leaveType)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Loại nghỉ phép không hợp lệ");
        }

        LocalDate today = LocalDate.now(clock);
        LocalDate startDate = request.startDate();
        LocalDate endDate = request.endDate();

        if (startDate.isBefore(today)) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Ngày bắt đầu nghỉ không được nằm trong quá khứ");
        }
        if (endDate.isBefore(startDate)) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Ngày kết thúc nghỉ phải bằng hoặc sau ngày bắt đầu nghỉ");
        }

        long totalDays = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        if (totalDays > MAX_LEAVE_DAYS) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Mỗi đơn xin nghỉ phép tối đa " + MAX_LEAVE_DAYS + " ngày liên tiếp");
        }

        if (leaveRequestRepository.existsOverlappingActiveRequest(staff.getId(), startDate, endDate)) {
            throw new BusinessException(
                    ErrorCode.CONFLICT,
                    "Bạn đã có đơn xin nghỉ phép đang chờ duyệt hoặc đã được duyệt trùng khoảng thời gian này");
        }

        String prefix = "NP-" + today.format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        String code = codeSequenceService.nextCode(prefix, 3, leaveRequestRepository::existsByRequestCode);

        StaffLeaveRequest entity = new StaffLeaveRequest();
        entity.setRequestCode(code);
        entity.setStaffId(staff.getId());
        entity.setUserId(currentUserId);
        entity.setLeaveType(leaveType);
        entity.setStartDate(startDate);
        entity.setEndDate(endDate);
        entity.setTotalDays((int) totalDays);
        entity.setReason(request.reason().trim());
        entity.setHandoverNotes(blankToNull(request.handoverNotes()));
        entity.setStatus(STATUS_PENDING);
        entity.setCreatedBy(currentUserId);
        entity.setUpdatedBy(currentUserId);

        StaffLeaveRequest saved = leaveRequestRepository.save(entity);

        auditTrailService.record("LEAVE_CREATE", "staff_leave_requests", saved.getId(), null, Map.of(
                "requestCode", saved.getRequestCode(),
                "staffId", saved.getStaffId(),
                "leaveType", saved.getLeaveType(),
                "startDate", saved.getStartDate().toString(),
                "endDate", saved.getEndDate().toString(),
                "totalDays", saved.getTotalDays(),
                "status", saved.getStatus()
        ));

        log.info("Nhân sự [{}] gửi đơn xin nghỉ phép [{}] ({} -> {}, {} ngày)",
                staff.getStaffCode(), saved.getRequestCode(), startDate, endDate, totalDays);

        if (userNotificationService != null) {
            userNotificationService.notifyRole(
                    "ROLE_ADMIN",
                    "LEAVE_REQUEST_SUBMITTED",
                    UserNotificationService.SEVERITY_INFO,
                    "Đơn xin nghỉ phép mới cần duyệt",
                    staff.getFullName() + " vừa gửi đơn " + saved.getRequestCode()
                            + " nghỉ từ " + VN_DATE_FMT.format(startDate) + " đến " + VN_DATE_FMT.format(endDate)
                            + " (" + totalDays + " ngày). Lý do: " + saved.getReason(),
                    "/admin/leave-requests",
                    saved.getId()
            );
        }

        return toResponse(saved);
    }

    @Transactional
    public LeaveRequestResponse cancelMyLeaveRequest(String id, String currentUserId) {
        StaffLeaveRequest entity = leaveRequestRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn xin nghỉ phép"));

        if (!entity.getUserId().equals(currentUserId)) {
            throw new BusinessException(
                    ErrorCode.FORBIDDEN,
                    "Bạn chỉ có quyền hủy đơn xin nghỉ phép của chính mình");
        }

        if (!STATUS_PENDING.equals(entity.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Chỉ có thể hủy đơn xin nghỉ phép đang ở trạng thái Chờ duyệt");
        }

        String oldStatus = entity.getStatus();
        entity.setStatus(STATUS_CANCELLED);
        entity.setUpdatedBy(currentUserId);
        StaffLeaveRequest saved = leaveRequestRepository.save(entity);

        auditTrailService.record("LEAVE_CANCEL", "staff_leave_requests", saved.getId(),
                Map.of("status", oldStatus),
                Map.of("requestCode", saved.getRequestCode(), "status", STATUS_CANCELLED));

        return toResponse(saved);
    }

    public PageResponse<LeaveRequestResponse> getMyLeaveRequests(String currentUserId, String status, Pageable pageable) {
        String normalizedStatus = normalizeStatus(status);
        Page<StaffLeaveRequest> page = leaveRequestRepository.findMyRequests(currentUserId, normalizedStatus, pageable);
        return toPageResponse(page);
    }

    public LeaveSummaryResponse getMySummary(String currentUserId) {
        long pending = leaveRequestRepository.countByUserIdAndStatus(currentUserId, STATUS_PENDING);
        long approved = leaveRequestRepository.countByUserIdAndStatus(currentUserId, STATUS_APPROVED);
        long rejected = leaveRequestRepository.countByUserIdAndStatus(currentUserId, STATUS_REJECTED);
        long cancelled = leaveRequestRepository.countByUserIdAndStatus(currentUserId, STATUS_CANCELLED);

        LocalDate today = LocalDate.now(clock);
        LocalDate yearStart = LocalDate.of(today.getYear(), 1, 1);
        LocalDate yearEnd = LocalDate.of(today.getYear(), 12, 31);
        long approvedDays = leaveRequestRepository.sumApprovedDaysByUserInRange(currentUserId, yearStart, yearEnd);

        return new LeaveSummaryResponse(pending + approved + rejected + cancelled, pending, approved, rejected, cancelled, approvedDays);
    }

    public PageResponse<LeaveRequestResponse> searchForAdmin(String status, String search, Pageable pageable) {
        String normalizedStatus = normalizeStatus(status);
        String kw = (search == null || search.isBlank()) ? null : "%" + search.trim().toLowerCase() + "%";
        Page<StaffLeaveRequest> page = leaveRequestRepository.searchForAdmin(normalizedStatus, kw, pageable);
        return toPageResponse(page);
    }

    public LeaveSummaryResponse getAdminSummary() {
        long pending = leaveRequestRepository.countByStatus(STATUS_PENDING);
        long approved = leaveRequestRepository.countByStatus(STATUS_APPROVED);
        long rejected = leaveRequestRepository.countByStatus(STATUS_REJECTED);
        long cancelled = leaveRequestRepository.countByStatus(STATUS_CANCELLED);
        return new LeaveSummaryResponse(pending + approved + rejected + cancelled, pending, approved, rejected, cancelled, 0);
    }

    @Transactional
    public LeaveRequestResponse approveLeaveRequest(String id, ReviewLeaveRequest request, String adminUserId) {
        StaffLeaveRequest entity = leaveRequestRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn xin nghỉ phép"));

        if (!STATUS_PENDING.equals(entity.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Đơn xin nghỉ phép [" + entity.getRequestCode() + "] đã được xử lý trước đó");
        }

        String oldStatus = entity.getStatus();
        entity.setStatus(STATUS_APPROVED);
        entity.setReviewedBy(adminUserId);
        entity.setReviewedAt(Instant.now(clock));
        entity.setReviewNote(request != null ? blankToNull(request.reviewNote()) : null);
        entity.setUpdatedBy(adminUserId);
        StaffLeaveRequest saved = leaveRequestRepository.save(entity);

        // Nếu khoảng nghỉ bao gồm hôm nay -> tự động chuyển trạng thái nhân sự sang ON_LEAVE
        LocalDate today = LocalDate.now(clock);
        boolean coversToday = !saved.getStartDate().isAfter(today) && !saved.getEndDate().isBefore(today);
        if (coversToday) {
            staffProfileRepository.findById(saved.getStaffId()).ifPresent(staff -> {
                if ("ACTIVE".equalsIgnoreCase(staff.getStatus())) {
                    staff.setStatus("ON_LEAVE");
                    staffProfileRepository.save(staff);
                }
            });
        }

        auditTrailService.record("LEAVE_APPROVE", "staff_leave_requests", saved.getId(),
                Map.of("status", oldStatus),
                Map.of(
                        "requestCode", saved.getRequestCode(),
                        "status", STATUS_APPROVED,
                        "reviewNote", saved.getReviewNote() != null ? saved.getReviewNote() : "",
                        "staffMarkedOnLeave", coversToday
                ));

        log.info("Admin [{}] đã DUYỆT đơn nghỉ phép [{}] (staffMarkedOnLeave={})",
                adminUserId, saved.getRequestCode(), coversToday);

        if (userNotificationService != null) {
            String notePart = saved.getReviewNote() != null ? " Ghi chú: " + saved.getReviewNote() : "";
            userNotificationService.notifyUser(
                    saved.getUserId(),
                    "LEAVE_REQUEST_APPROVED",
                    UserNotificationService.SEVERITY_SUCCESS,
                    "Đơn xin nghỉ phép đã được duyệt",
                    "Quản trị viên đã đồng ý đơn " + saved.getRequestCode()
                            + " (" + VN_DATE_FMT.format(saved.getStartDate()) + " → " + VN_DATE_FMT.format(saved.getEndDate())
                            + ", " + saved.getTotalDays() + " ngày)." + notePart,
                    "/leave-requests",
                    saved.getId()
            );
        }

        return toResponse(saved);
    }

    @Transactional
    public LeaveRequestResponse rejectLeaveRequest(String id, ReviewLeaveRequest request, String adminUserId) {
        StaffLeaveRequest entity = leaveRequestRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn xin nghỉ phép"));

        if (!STATUS_PENDING.equals(entity.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_STATE_TRANSITION,
                    "Đơn xin nghỉ phép [" + entity.getRequestCode() + "] đã được xử lý trước đó");
        }

        String note = request != null ? blankToNull(request.reviewNote()) : null;
        if (note == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng nhập lý do từ chối đơn xin nghỉ phép");
        }

        String oldStatus = entity.getStatus();
        entity.setStatus(STATUS_REJECTED);
        entity.setReviewedBy(adminUserId);
        entity.setReviewedAt(Instant.now(clock));
        entity.setReviewNote(note);
        entity.setUpdatedBy(adminUserId);
        StaffLeaveRequest saved = leaveRequestRepository.save(entity);

        auditTrailService.record("LEAVE_REJECT", "staff_leave_requests", saved.getId(),
                Map.of("status", oldStatus),
                Map.of(
                        "requestCode", saved.getRequestCode(),
                        "status", STATUS_REJECTED,
                        "reviewNote", note
                ));

        log.info("Admin [{}] đã TỪ CHỐI đơn nghỉ phép [{}] - Lý do: {}",
                adminUserId, saved.getRequestCode(), note);

        if (userNotificationService != null) {
            userNotificationService.notifyUser(
                    saved.getUserId(),
                    "LEAVE_REQUEST_REJECTED",
                    UserNotificationService.SEVERITY_ERROR,
                    "Đơn xin nghỉ phép bị từ chối",
                    "Quản trị viên đã từ chối đơn " + saved.getRequestCode()
                            + " (" + VN_DATE_FMT.format(saved.getStartDate()) + " → " + VN_DATE_FMT.format(saved.getEndDate())
                            + "). Lý do: " + note,
                    "/leave-requests",
                    saved.getId()
            );
        }

        return toResponse(saved);
    }

    private PageResponse<LeaveRequestResponse> toPageResponse(Page<StaffLeaveRequest> page) {
        List<StaffLeaveRequest> rows = page.getContent();
        if (rows.isEmpty()) {
            return PageResponse.from(page.map(r -> null));
        }

        Set<String> staffIds = rows.stream().map(StaffLeaveRequest::getStaffId).collect(Collectors.toSet());
        Map<String, StaffProfile> staffMap = staffProfileRepository.findAllById(staffIds).stream()
                .collect(Collectors.toMap(StaffProfile::getId, Function.identity()));

        Set<String> userIds = new HashSet<>();
        rows.forEach(r -> {
            userIds.add(r.getUserId());
            if (r.getReviewedBy() != null) userIds.add(r.getReviewedBy());
        });
        Map<String, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        Set<String> specialtyIds = staffMap.values().stream()
                .map(StaffProfile::getSpecialtyId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, String> specialtyNames = specialtyIds.isEmpty() ? Map.of()
                : specialtyRepository.findAllById(specialtyIds).stream()
                .collect(Collectors.toMap(Specialty::getId, Specialty::getName, (a, b) -> a));

        Set<String> roomIds = staffMap.values().stream()
                .map(StaffProfile::getRoomId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, String> roomNames = roomIds.isEmpty() ? Map.of()
                : roomRepository.findAllById(roomIds).stream()
                .collect(Collectors.toMap(Room::getId, Room::getName, (a, b) -> a));

        return PageResponse.from(page.map(r -> mapRow(r, staffMap, userMap, specialtyNames, roomNames)));
    }

    private LeaveRequestResponse toResponse(StaffLeaveRequest r) {
        StaffProfile staff = staffProfileRepository.findById(r.getStaffId()).orElse(null);
        Map<String, StaffProfile> staffMap = staff != null ? Map.of(staff.getId(), staff) : Map.of();

        Set<String> userIds = new HashSet<>();
        userIds.add(r.getUserId());
        if (r.getReviewedBy() != null) userIds.add(r.getReviewedBy());
        Map<String, User> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        Map<String, String> specialtyNames = (staff != null && staff.getSpecialtyId() != null)
                ? specialtyRepository.findById(staff.getSpecialtyId())
                .map(s -> Map.of(s.getId(), s.getName())).orElse(Map.of())
                : Map.of();

        Map<String, String> roomNames = (staff != null && staff.getRoomId() != null)
                ? roomRepository.findById(staff.getRoomId())
                .map(rm -> Map.of(rm.getId(), rm.getName())).orElse(Map.of())
                : Map.of();

        return mapRow(r, staffMap, userMap, specialtyNames, roomNames);
    }

    private LeaveRequestResponse mapRow(
            StaffLeaveRequest r,
            Map<String, StaffProfile> staffMap,
            Map<String, User> userMap,
            Map<String, String> specialtyNames,
            Map<String, String> roomNames
    ) {
        StaffProfile staff = staffMap.get(r.getStaffId());
        User user = userMap.get(r.getUserId());
        User reviewer = r.getReviewedBy() != null ? userMap.get(r.getReviewedBy()) : null;

        List<String> roles = user != null && user.getRoles() != null
                ? user.getRoles().stream().map(Role::getCode).sorted().toList()
                : List.of();

        return new LeaveRequestResponse(
                r.getId(),
                r.getRequestCode(),
                r.getStaffId(),
                staff != null ? staff.getStaffCode() : null,
                staff != null ? staff.getFullName() : (user != null ? user.getUsername() : "Nhân sự"),
                staff != null ? staff.getPhone() : null,
                staff != null ? staff.getStatus() : null,
                roles,
                staff != null && staff.getSpecialtyId() != null ? specialtyNames.get(staff.getSpecialtyId()) : null,
                staff != null && staff.getRoomId() != null ? roomNames.get(staff.getRoomId()) : null,
                r.getLeaveType(),
                r.getStartDate(),
                r.getEndDate(),
                r.getTotalDays(),
                r.getReason(),
                r.getHandoverNotes(),
                r.getStatus(),
                r.getReviewedBy(),
                reviewer != null ? reviewer.getUsername() : null,
                r.getReviewedAt(),
                r.getReviewNote(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status.trim())) {
            return null;
        }
        return status.trim().toUpperCase();
    }

    private String blankToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

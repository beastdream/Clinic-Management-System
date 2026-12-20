package com.clinicmanagement.staff.service;

import com.clinicmanagement.audit.service.AuditTrailService;
import com.clinicmanagement.clinic.repository.RoomRepository;
import com.clinicmanagement.clinic.repository.SpecialtyRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.sequence.CodeSequenceService;
import com.clinicmanagement.notification.service.UserNotificationService;
import com.clinicmanagement.staff.dto.LeaveRequestDtos.*;
import com.clinicmanagement.staff.entity.StaffLeaveRequest;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffLeaveRequestRepository;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import com.clinicmanagement.user.entity.User;
import com.clinicmanagement.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StaffLeaveRequestServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);
    private static final String USER_DOC = "user-doc-1";
    private static final String USER_ADMIN = "user-admin-1";
    private static final String STAFF_DOC = "staff-doc-1";

    @Mock StaffLeaveRequestRepository leaveRequestRepository;
    @Mock StaffProfileRepository staffProfileRepository;
    @Mock UserRepository userRepository;
    @Mock SpecialtyRepository specialtyRepository;
    @Mock RoomRepository roomRepository;
    @Mock CodeSequenceService codeSequenceService;
    @Mock AuditTrailService auditTrailService;
    @Mock UserNotificationService userNotificationService;

    private StaffLeaveRequestService service;
    private StaffProfile doctorProfile;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZONE).plusHours(9).toInstant(), ZONE);
        service = new StaffLeaveRequestService(
                leaveRequestRepository, staffProfileRepository, userRepository,
                specialtyRepository, roomRepository, codeSequenceService, auditTrailService, userNotificationService, clock);

        doctorProfile = new StaffProfile();
        doctorProfile.setId(STAFF_DOC);
        doctorProfile.setUserId(USER_DOC);
        doctorProfile.setStaffCode("NV-BS-001");
        doctorProfile.setFullName("BS. Nguyễn Văn Minh");
        doctorProfile.setPhone("0912111001");
        doctorProfile.setStatus("ACTIVE");

        User docUser = new User();
        docUser.setId(USER_DOC);
        docUser.setUsername("bs_minh");

        User adminUser = new User();
        adminUser.setId(USER_ADMIN);
        adminUser.setUsername("admin");

        when(staffProfileRepository.findByUserId(USER_DOC)).thenReturn(Optional.of(doctorProfile));
        when(staffProfileRepository.findById(STAFF_DOC)).thenReturn(Optional.of(doctorProfile));
        when(userRepository.findAllById(anyIterable())).thenReturn(List.of(docUser, adminUser));
        when(codeSequenceService.nextCode(anyString(), anyInt(), any()))
                .thenAnswer(inv -> inv.getArgument(0, String.class) + "001");
        when(leaveRequestRepository.save(any(StaffLeaveRequest.class))).thenAnswer(inv -> {
            StaffLeaveRequest r = inv.getArgument(0);
            if (r.getId() == null) r.setId("leave-1");
            return r;
        });
    }

    @Test
    @DisplayName("Nhân sự tạo đơn nghỉ phép hợp lệ -> tính đúng số ngày, sinh mã NP-... và ghi audit")
    void createLeaveRequestSuccess() {
        CreateLeaveRequest req = new CreateLeaveRequest(
                "ANNUAL_LEAVE",
                TODAY.plusDays(2),
                TODAY.plusDays(4),
                "Nghỉ phép năm giải quyết việc gia đình",
                "BS. Đức trực thay Phòng Nội 101"
        );
        when(leaveRequestRepository.existsOverlappingActiveRequest(eq(STAFF_DOC), any(), any())).thenReturn(false);

        LeaveRequestResponse res = service.createLeaveRequest(req, USER_DOC);

        assertThat(res.requestCode()).isEqualTo("NP-20261220-001");
        assertThat(res.totalDays()).isEqualTo(3);
        assertThat(res.status()).isEqualTo("PENDING");
        assertThat(res.staffName()).isEqualTo("BS. Nguyễn Văn Minh");
        verify(auditTrailService).record(eq("LEAVE_CREATE"), eq("staff_leave_requests"), eq("leave-1"), isNull(), any());
        verify(userNotificationService).notifyRole(eq("ROLE_ADMIN"), eq("LEAVE_REQUEST_SUBMITTED"), any(), any(), any(), eq("/admin/leave-requests"), eq("leave-1"));
    }

    @Test
    @DisplayName("Chặn tạo đơn với ngày bắt đầu trong quá khứ hoặc ngày kết thúc nhỏ hơn ngày bắt đầu")
    void createLeaveRequestRejectsInvalidDates() {
        CreateLeaveRequest pastReq = new CreateLeaveRequest(
                "SICK_LEAVE", TODAY.minusDays(1), TODAY, "Nghỉ ốm đột xuất", null);
        assertThatThrownBy(() -> service.createLeaveRequest(pastReq, USER_DOC))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_REQUEST);

        CreateLeaveRequest reversedReq = new CreateLeaveRequest(
                "PERSONAL_LEAVE", TODAY.plusDays(3), TODAY.plusDays(1), "Nghỉ việc riêng", null);
        assertThatThrownBy(() -> service.createLeaveRequest(reversedReq, USER_DOC))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_REQUEST);
    }

    @Test
    @DisplayName("Chặn tạo đơn trùng ngày với đơn đang chờ duyệt hoặc đã duyệt")
    void createLeaveRequestRejectsOverlap() {
        CreateLeaveRequest req = new CreateLeaveRequest(
                "ANNUAL_LEAVE", TODAY.plusDays(1), TODAY.plusDays(2), "Trùng lịch nghỉ cũ", null);
        when(leaveRequestRepository.existsOverlappingActiveRequest(STAFF_DOC, TODAY.plusDays(1), TODAY.plusDays(2)))
                .thenReturn(true);

        assertThatThrownBy(() -> service.createLeaveRequest(req, USER_DOC))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("Chỉ chủ đơn mới được hủy đơn đang PENDING; người khác hủy bị 403 FORBIDDEN")
    void cancelOwnershipCheck() {
        StaffLeaveRequest existing = pendingEntity(TODAY.plusDays(2), TODAY.plusDays(3));
        when(leaveRequestRepository.findById("leave-1")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.cancelMyLeaveRequest("leave-1", "another-user"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.FORBIDDEN);

        LeaveRequestResponse cancelled = service.cancelMyLeaveRequest("leave-1", USER_DOC);
        assertThat(cancelled.status()).isEqualTo("CANCELLED");
        verify(auditTrailService).record(eq("LEAVE_CANCEL"), eq("staff_leave_requests"), eq("leave-1"), any(), any());
    }

    @Test
    @DisplayName("Admin duyệt đơn nghỉ phép trùng ngày hôm nay -> tự động chuyển staff_profiles.status = ON_LEAVE")
    void approveLeaveCoveringTodayMarksStaffOnLeave() {
        StaffLeaveRequest existing = pendingEntity(TODAY, TODAY.plusDays(1));
        when(leaveRequestRepository.findById("leave-1")).thenReturn(Optional.of(existing));

        LeaveRequestResponse approved = service.approveLeaveRequest(
                "leave-1", new ReviewLeaveRequest("Đồng ý, đã sắp xếp bác sĩ trực thay"), USER_ADMIN);

        assertThat(approved.status()).isEqualTo("APPROVED");
        assertThat(approved.reviewedBy()).isEqualTo(USER_ADMIN);
        assertThat(doctorProfile.getStatus()).isEqualTo("ON_LEAVE");
        verify(staffProfileRepository).save(doctorProfile);
        verify(auditTrailService).record(eq("LEAVE_APPROVE"), eq("staff_leave_requests"), eq("leave-1"), any(), any());
        verify(userNotificationService).notifyUser(eq(USER_DOC), eq("LEAVE_REQUEST_APPROVED"), eq("SUCCESS"), any(), any(), eq("/leave-requests"), eq("leave-1"));
    }

    @Test
    @DisplayName("Admin duyệt đơn nghỉ trong tương lai -> duyệt đơn nhưng chưa đổi trạng thái nhân sự hôm nay")
    void approveFutureLeaveKeepsStaffActive() {
        StaffLeaveRequest existing = pendingEntity(TODAY.plusDays(5), TODAY.plusDays(6));
        when(leaveRequestRepository.findById("leave-1")).thenReturn(Optional.of(existing));

        LeaveRequestResponse approved = service.approveLeaveRequest("leave-1", new ReviewLeaveRequest("OK"), USER_ADMIN);

        assertThat(approved.status()).isEqualTo("APPROVED");
        assertThat(doctorProfile.getStatus()).isEqualTo("ACTIVE");
        verify(staffProfileRepository, never()).save(any());
    }

    @Test
    @DisplayName("Admin từ chối bắt buộc có lý do và không thể xử lý lại đơn đã duyệt/từ chối")
    void rejectRequiresReasonAndBlocksDoubleReview() {
        StaffLeaveRequest existing = pendingEntity(TODAY.plusDays(2), TODAY.plusDays(3));
        when(leaveRequestRepository.findById("leave-1")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.rejectLeaveRequest("leave-1", new ReviewLeaveRequest("   "), USER_ADMIN))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_REQUEST);

        LeaveRequestResponse rejected = service.rejectLeaveRequest(
                "leave-1", new ReviewLeaveRequest("Thiếu nhân sự trực chuyên khoa ngày này"), USER_ADMIN);
        assertThat(rejected.status()).isEqualTo("REJECTED");
        assertThat(rejected.reviewNote()).isEqualTo("Thiếu nhân sự trực chuyên khoa ngày này");
        verify(userNotificationService).notifyUser(eq(USER_DOC), eq("LEAVE_REQUEST_REJECTED"), eq("ERROR"), any(), any(), eq("/leave-requests"), eq("leave-1"));

        assertThatThrownBy(() -> service.approveLeaveRequest("leave-1", new ReviewLeaveRequest("Duyệt lại"), USER_ADMIN))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
    }

    private StaffLeaveRequest pendingEntity(LocalDate start, LocalDate end) {
        StaffLeaveRequest e = new StaffLeaveRequest();
        e.setId("leave-1");
        e.setRequestCode("NP-20261220-001");
        e.setStaffId(STAFF_DOC);
        e.setUserId(USER_DOC);
        e.setLeaveType("ANNUAL_LEAVE");
        e.setStartDate(start);
        e.setEndDate(end);
        e.setTotalDays((int) (end.toEpochDay() - start.toEpochDay() + 1));
        e.setReason("Nghỉ phép năm");
        e.setStatus("PENDING");
        return e;
    }
}

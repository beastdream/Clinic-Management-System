package com.clinicmanagement.admin.service;

import com.clinicmanagement.admin.dto.AdminResetPasswordRequest;
import com.clinicmanagement.admin.dto.MasterDataDtos.AdminServiceItemDto;
import com.clinicmanagement.admin.dto.MasterDataDtos.CreateSpecialtyRequest;
import com.clinicmanagement.admin.dto.ReportDtos.AdminReportSummaryDto;
import com.clinicmanagement.admin.dto.ReportDtos.DoctorWorkloadDto;
import com.clinicmanagement.admin.dto.StaffDtos.AdminStaffDto;
import com.clinicmanagement.admin.dto.StaffDtos.CreateStaffRequest;
import com.clinicmanagement.admin.dto.StaffDtos.UpdateStaffRequest;
import com.clinicmanagement.admin.dto.UpdateUserStatusRequest;
import com.clinicmanagement.audit.entity.AuditLog;
import com.clinicmanagement.audit.repository.AuditLogRepository;
import com.clinicmanagement.clinic.entity.ServiceItem;
import com.clinicmanagement.clinic.entity.ServicePrice;
import com.clinicmanagement.clinic.entity.Specialty;
import com.clinicmanagement.clinic.repository.*;
import com.clinicmanagement.clinical.entity.Encounter;
import com.clinicmanagement.clinical.repository.EncounterRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.patient.repository.PatientRepository;
import com.clinicmanagement.patient.repository.PatientUserLinkRepository;
import com.clinicmanagement.security.CustomUserDetailsService;
import com.clinicmanagement.security.JwtAuthenticationFilter;
import com.clinicmanagement.security.JwtTokenProvider;
import com.clinicmanagement.security.UserPrincipal;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import com.clinicmanagement.user.entity.Role;
import com.clinicmanagement.user.entity.User;
import com.clinicmanagement.user.repository.RoleRepository;
import com.clinicmanagement.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminModuleTest {

    @Mock SpecialtyRepository specialtyRepository;
    @Mock RoomRepository roomRepository;
    @Mock ServiceItemRepository serviceItemRepository;
    @Mock ServicePriceRepository servicePriceRepository;
    @Mock ClinicRepository clinicRepository;
    @Mock StaffProfileRepository staffProfileRepository;
    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock PatientRepository patientRepository;
    @Mock PatientUserLinkRepository patientUserLinkRepository;
    @Mock EncounterRepository encounterRepository;
    @Mock AuditLogRepository auditLogRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock SystemSettingService systemSettingService;
    @Mock JwtTokenProvider tokenProvider;
    @Mock CustomUserDetailsService customUserDetailsService;

    AdminAuditHelper auditHelper;
    AdminMasterDataService masterDataService;
    AdminStaffService staffService;
    AdminUserService userService;
    AdminReportService reportService;
    AdminAuditLogService auditLogService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        auditHelper = new AdminAuditHelper(auditLogRepository, new ObjectMapper());
        masterDataService = new AdminMasterDataService(
                specialtyRepository, roomRepository, serviceItemRepository,
                servicePriceRepository, clinicRepository, auditHelper);
        staffService = new AdminStaffService(
                staffProfileRepository, userRepository, roleRepository,
                specialtyRepository, roomRepository, auditHelper,
                passwordEncoder, systemSettingService);
        userService = new AdminUserService(
                userRepository, staffProfileRepository, patientUserLinkRepository,
                patientRepository, auditHelper, passwordEncoder, systemSettingService);
        reportService = new AdminReportService(
                staffProfileRepository, userRepository, specialtyRepository,
                roomRepository, serviceItemRepository, patientRepository, encounterRepository);
        auditLogService = new AdminAuditLogService(auditLogRepository);
    }

    private Role role(String id, String code) {
        Role r = new Role();
        r.setId(id);
        r.setCode(code);
        r.setName(code);
        return r;
    }

    @Test
    void masterData_createSpecialtyAndToggleService_recordsAuditLogs() {
        when(specialtyRepository.findByCode("TM")).thenReturn(Optional.empty());
        when(specialtyRepository.save(any(Specialty.class))).thenAnswer(inv -> {
            Specialty s = inv.getArgument(0);
            s.setId("spec-1");
            return s;
        });

        Specialty created = masterDataService.createSpecialty(
                new CreateSpecialtyRequest("tm", "Tim Mạch", "Khám tim mạch", true), "admin");
        assertThat(created.getCode()).isEqualTo("TM");

        ServiceItem svc = new ServiceItem();
        svc.setId("svc-1");
        svc.setCode("KHAM_TM");
        svc.setName("Khám Tim mạch");
        svc.setServiceType("CONSULTATION");
        svc.setActive(true);

        ServicePrice price = new ServicePrice();
        price.setPrice(BigDecimal.valueOf(250000));

        when(serviceItemRepository.findById("svc-1")).thenReturn(Optional.of(svc));
        when(serviceItemRepository.save(any(ServiceItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(servicePriceRepository.findFirstByServiceIdAndActiveTrueOrderByEffectiveFromDesc("svc-1"))
                .thenReturn(Optional.of(price));

        AdminServiceItemDto toggled = masterDataService.toggleService("svc-1", "admin");
        assertThat(toggled.active()).isFalse();
        assertThat(toggled.currentPrice()).isEqualByComparingTo("250000");
        verify(auditLogRepository, times(2)).save(any(AuditLog.class));
    }

    @Test
    void staffService_createMultiRoleStaff_assignsMultipleRolesAndAudits() {
        when(systemSettingService.getPasswordMinLength()).thenReturn(8);
        when(userRepository.existsByUsername("nv_danang")).thenReturn(false);
        when(staffProfileRepository.existsByStaffCode("NV-DN-01")).thenReturn(false);
        when(roleRepository.findByCode("ROLE_RECEPTIONIST")).thenReturn(Optional.of(role("r2", "ROLE_RECEPTIONIST")));
        when(roleRepository.findByCode("ROLE_CASHIER")).thenReturn(Optional.of(role("r4", "ROLE_CASHIER")));
        when(passwordEncoder.encode("MatKhau@123")).thenReturn("hashed");

        User savedUser = new User();
        savedUser.setId("u-10");
        savedUser.setUsername("nv_danang");
        savedUser.setStaff(true);
        savedUser.setRoles(Set.of(role("r2", "ROLE_RECEPTIONIST"), role("r4", "ROLE_CASHIER")));
        when(userRepository.save(any(User.class))).thenReturn(savedUser);

        StaffProfile savedSp = new StaffProfile();
        savedSp.setId("sp-10");
        savedSp.setUserId("u-10");
        savedSp.setStaffCode("NV-DN-01");
        savedSp.setFullName("Trần Thu Hà");
        savedSp.setStatus("ACTIVE");
        when(staffProfileRepository.save(any(StaffProfile.class))).thenReturn(savedSp);

        when(staffProfileRepository.findAll()).thenReturn(List.of(savedSp));
        when(specialtyRepository.findAll()).thenReturn(List.of());
        when(roomRepository.findAll()).thenReturn(List.of());
        when(userRepository.findAll()).thenReturn(List.of(savedUser));

        CreateStaffRequest req = new CreateStaffRequest(
                "nv_danang", "MatKhau@123", "nv-dn-01", "Trần Thu Hà", "FEMALE",
                LocalDate.of(1996, 3, 12), "0912345678", "ha@clinic.vn",
                null, null, null, "Cử nhân",
                List.of("ROLE_RECEPTIONIST", "ROLE_CASHIER")
        );

        AdminStaffDto dto = staffService.createStaff(req, "admin-1", "admin");
        assertThat(dto.roles()).containsExactlyInAnyOrder("ROLE_CASHIER", "ROLE_RECEPTIONIST");
        verify(auditLogRepository).save(any(AuditLog.class));
    }

    @Test
    void staffService_rejectsUnknownRoleAndBlocksAdminSelfDemotion() {
        when(systemSettingService.getPasswordMinLength()).thenReturn(8);
        when(userRepository.existsByUsername("test_u")).thenReturn(false);
        when(staffProfileRepository.existsByStaffCode("NV-01")).thenReturn(false);
        when(roleRepository.findByCode("ROLE_NURSE")).thenReturn(Optional.empty());

        CreateStaffRequest invalidRoleReq = new CreateStaffRequest(
                "test_u", "MatKhau@123", "NV-01", "Test", "MALE", null, "0900000001",
                null, null, null, null, null, List.of("ROLE_NURSE"));

        assertThatThrownBy(() -> staffService.createStaff(invalidRoleReq, "admin-1", "admin"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);

        // Self-demotion check
        StaffProfile adminProfile = new StaffProfile();
        adminProfile.setId("sp-admin");
        adminProfile.setUserId("admin-1");
        adminProfile.setFullName("Admin");
        adminProfile.setStatus("ACTIVE");
        when(staffProfileRepository.findById("sp-admin")).thenReturn(Optional.of(adminProfile));
        when(roleRepository.findByCode("ROLE_DOCTOR")).thenReturn(Optional.of(role("r3", "ROLE_DOCTOR")));

        UpdateStaffRequest demoteSelf = new UpdateStaffRequest(
                "Admin", "MALE", null, "0900000001", null, null, null, null, null, "ACTIVE",
                List.of("ROLE_DOCTOR"));

        assertThatThrownBy(() -> staffService.updateStaff("sp-admin", demoteSelf, "admin-1", "admin"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ROLE_ADMIN");
    }

    @Test
    void userService_blocksAdminSelfLockAndEnforcesPasswordPolicy() {
        User adminUser = new User();
        adminUser.setId("admin-1");
        adminUser.setUsername("admin");
        adminUser.setStatus("ACTIVE");
        when(userRepository.findById("admin-1")).thenReturn(Optional.of(adminUser));

        assertThatThrownBy(() -> userService.updateUserStatus(
                "admin-1", new UpdateUserStatusRequest("LOCKED", "test"), "admin-1", "admin"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("tự khóa");

        when(systemSettingService.getPasswordMinLength()).thenReturn(8);
        assertThatThrownBy(() -> userService.resetUserPassword(
                "admin-1", new AdminResetPasswordRequest("12345"), "admin-1", "admin"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("tối thiểu 8");
    }

    @Test
    void reportService_countsDoctorsByRoleRegardlessOfStaffCodeAndIgnoresDeletedEncounters() {
        User docUser = new User();
        docUser.setId("u-doc");
        docUser.setStaff(true);
        docUser.setRoles(Set.of(role("r3", "ROLE_DOCTOR")));

        StaffProfile docProfile = new StaffProfile();
        docProfile.setId("sp-doc");
        docProfile.setUserId("u-doc");
        docProfile.setStaffCode("BS-CUSTOM-01"); // Không cần tiền tố NV-BS vẫn được tính!
        docProfile.setFullName("BS. Lê Hoàng");
        docProfile.setSpecialtyId("spec-1");

        Specialty spec = new Specialty();
        spec.setId("spec-1");
        spec.setCode("NOI");
        spec.setName("Nội Tổng Quát");

        Encounter validEnc = new Encounter();
        validEnc.setId("e1");
        validEnc.setDoctorId("sp-doc");
        validEnc.setStatus("COMPLETED");

        Encounter deletedEnc = new Encounter();
        deletedEnc.setId("e2");
        deletedEnc.setDoctorId("sp-doc");
        deletedEnc.setStatus("COMPLETED");
        deletedEnc.setDeletedAt(Instant.now());

        when(userRepository.findAll()).thenReturn(List.of(docUser));
        when(staffProfileRepository.findAll()).thenReturn(List.of(docProfile));
        when(staffProfileRepository.count()).thenReturn(1L);
        when(specialtyRepository.count()).thenReturn(1L);
        when(specialtyRepository.findAll()).thenReturn(List.of(spec));
        when(roomRepository.count()).thenReturn(2L);
        when(serviceItemRepository.count()).thenReturn(5L);
        when(patientRepository.countByDeletedAtIsNull()).thenReturn(10L);
        when(encounterRepository.findAll()).thenReturn(List.of(validEnc, deletedEnc));

        AdminReportSummaryDto summary = reportService.getSummary();
        assertThat(summary.totalDoctors()).isEqualTo(1L);
        assertThat(summary.totalEncounters()).isEqualTo(1L);
        assertThat(summary.staffByRole()).containsEntry("ROLE_DOCTOR", 1L);

        List<DoctorWorkloadDto> workload = reportService.getDoctorWorkload();
        assertThat(workload).hasSize(1);
        assertThat(workload.get(0).staffCode()).isEqualTo("BS-CUSTOM-01");
        assertThat(workload.get(0).completedEncounters()).isEqualTo(1L);
    }

    @Test
    void auditLogService_securityAlertFilterMatchesLoginFailedAndAccountLocked() {
        AuditLog failed = new AuditLog();
        failed.setId("a1");
        failed.setAction("LOGIN_FAILED");
        failed.setUsername("bs_minh");

        AuditLog locked = new AuditLog();
        locked.setId("a2");
        locked.setAction("ACCOUNT_LOCKED");
        locked.setUsername("bs_minh");

        AuditLog normal = new AuditLog();
        normal.setId("a3");
        normal.setAction("LOGIN");
        normal.setUsername("admin");

        when(auditLogRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(failed, locked, normal));

        var alerts = auditLogService.getAuditLogs("SECURITY_ALERT", null, 50);
        assertThat(alerts).hasSize(2);
    }

    @Test
    void jwtFilter_blocksNonAdminDuringMaintenanceModeButAllowsAdmin() throws Exception {
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                tokenProvider, customUserDetailsService, systemSettingService, new ObjectMapper().findAndRegisterModules());

        when(tokenProvider.validateToken("tok-doc")).thenReturn(true);
        when(tokenProvider.getUserIdFromToken("tok-doc")).thenReturn("u-doc");
        User doc = new User();
        doc.setId("u-doc");
        doc.setUsername("bs_minh");
        doc.setStatus("ACTIVE");
        doc.setRoles(Set.of(role("r3", "ROLE_DOCTOR")));
        when(customUserDetailsService.loadUserById("u-doc")).thenReturn(UserPrincipal.create(doc));

        when(systemSettingService.isMaintenanceMode()).thenReturn(true);
        when(systemSettingService.getMaintenanceMessage()).thenReturn("Hệ thống đang bảo trì");

        MockHttpServletRequest docReq = new MockHttpServletRequest("GET", "/api/v1/clinical/encounters");
        docReq.addHeader("Authorization", "Bearer tok-doc");
        MockHttpServletResponse docRes = new MockHttpServletResponse();
        FilterChain docChain = mock(FilterChain.class);

        filter.doFilter(docReq, docRes, docChain);

        assertThat(docRes.getStatus()).isEqualTo(503);
        assertThat(docRes.getContentAsString()).contains("SYSTEM_MAINTENANCE_MODE");
        verify(docChain, never()).doFilter(any(), any());

        // Admin should pass right through during maintenance mode
        when(tokenProvider.validateToken("tok-admin")).thenReturn(true);
        when(tokenProvider.getUserIdFromToken("tok-admin")).thenReturn("u-admin");
        User admin = new User();
        admin.setId("u-admin");
        admin.setUsername("admin");
        admin.setStatus("ACTIVE");
        admin.setRoles(Set.of(role("r1", "ROLE_ADMIN")));
        when(customUserDetailsService.loadUserById("u-admin")).thenReturn(UserPrincipal.create(admin));

        MockHttpServletRequest adminReq = new MockHttpServletRequest("GET", "/api/v1/admin/settings");
        adminReq.addHeader("Authorization", "Bearer tok-admin");
        MockHttpServletResponse adminRes = new MockHttpServletResponse();
        FilterChain adminChain = mock(FilterChain.class);

        filter.doFilter(adminReq, adminRes, adminChain);

        assertThat(adminRes.getStatus()).isEqualTo(200);
        verify(adminChain).doFilter(any(), any());
    }
}

package com.clinicmanagement.patient.service;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.sequence.CodeSequenceService;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.patient.entity.PatientUserLink;
import com.clinicmanagement.patient.repository.PatientRepository;
import com.clinicmanagement.patient.repository.PatientUserLinkRepository;
import com.clinicmanagement.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Lỗi phát hiện khi kiểm thử hệ thống: bệnh nhân B gọi GET /api/v1/patients/{id} xem được hồ sơ hành chính
 * (CCCD, SĐT, địa chỉ, dị ứng) của bệnh nhân A. Sau khi sửa, bệnh nhân chỉ xem được hồ sơ của chính mình.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PatientServiceOwnershipTest {

    @Mock PatientRepository patientRepository;
    @Mock PatientUserLinkRepository patientUserLinkRepository;
    @Mock CodeSequenceService codeSequenceService;

    PatientService patientService;

    @BeforeEach
    void setUp() {
        patientService = new PatientService(patientRepository, patientUserLinkRepository, codeSequenceService);
        Patient a = new Patient();
        a.setPatientCode("BN-2026-0001");
        a.setFullName("Bệnh nhân A (giả lập)");
        when(patientRepository.findByIdAndDeletedAtIsNull("patient-a")).thenReturn(Optional.of(a));
        when(patientRepository.findByIdAndDeletedAtIsNull("patient-b")).thenReturn(Optional.of(new Patient()));
        PatientUserLink linkB = new PatientUserLink();
        linkB.setUserId("user-b");
        linkB.setPatientId("patient-b");
        when(patientUserLinkRepository.findByUserId("user-b")).thenReturn(Optional.of(linkB));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void loginAs(String userId, String role) {
        UserPrincipal principal = new UserPrincipal(userId, userId, "x", userId + "@example.test", !"ROLE_PATIENT".equals(role),
                true, true, List.of(new SimpleGrantedAuthority(role)), Set.of(role), Set.of());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @Test
    void patient_cannotReadAnotherPatientsRecord() {
        loginAs("user-b", "ROLE_PATIENT");
        assertThatThrownBy(() -> patientService.getPatientById("patient-a"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.DATA_OWNERSHIP_VIOLATION);
    }

    @Test
    void patient_canReadOwnRecord() {
        loginAs("user-b", "ROLE_PATIENT");
        assertThat(patientService.getPatientById("patient-b")).isNotNull();
    }

    @Test
    void patientWithoutLinkedRecord_isDenied() {
        loginAs("user-unlinked", "ROLE_PATIENT");
        assertThatThrownBy(() -> patientService.getPatientById("patient-a"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void doctor_canReadAnyRecord() {
        loginAs("user-doctor", "ROLE_DOCTOR");
        assertThat(patientService.getPatientById("patient-a").getPatientCode()).isEqualTo("BN-2026-0001");
    }
}

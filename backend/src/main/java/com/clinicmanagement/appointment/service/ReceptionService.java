package com.clinicmanagement.appointment.service;

import com.clinicmanagement.appointment.dto.ReceptionDtos.ReceptionPatientResponse;
import com.clinicmanagement.appointment.dto.ReceptionDtos.RegisterPatientRequest;
import com.clinicmanagement.audit.service.AuditTrailService;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.patient.dto.CreatePatientRequest;
import com.clinicmanagement.patient.dto.PatientResponse;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.patient.repository.PatientRepository;
import com.clinicmanagement.patient.repository.PatientUserLinkRepository;
import com.clinicmanagement.patient.service.PatientService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Tra cứu và đăng ký hồ sơ bệnh nhân tại quầy tiếp đón.
 * Chỉ trả về thông tin hành chính, không kèm dữ liệu lâm sàng.
 */
@Service
public class ReceptionService {

    private static final int MAX_RESULTS = 30;

    private final PatientRepository patientRepository;
    private final PatientUserLinkRepository patientUserLinkRepository;
    private final PatientService patientService;
    private final AuditTrailService auditTrailService;

    public ReceptionService(PatientRepository patientRepository,
                            PatientUserLinkRepository patientUserLinkRepository,
                            PatientService patientService,
                            AuditTrailService auditTrailService) {
        this.patientRepository = patientRepository;
        this.patientUserLinkRepository = patientUserLinkRepository;
        this.patientService = patientService;
        this.auditTrailService = auditTrailService;
    }

    @Transactional(readOnly = true)
    public List<ReceptionPatientResponse> searchPatients(String keyword) {
        if (keyword == null || keyword.trim().length() < 2) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Nhập ít nhất 2 ký tự (họ tên, SĐT, CCCD hoặc mã bệnh nhân) để tra cứu");
        }
        return patientRepository.searchForReception(keyword.trim(), PageRequest.of(0, MAX_RESULTS)).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ReceptionPatientResponse getPatient(String id) {
        return patientRepository.findByIdAndDeletedAtIsNull(id)
                .map(this::toResponse)
                .orElseThrow(() -> new BusinessException(ErrorCode.PATIENT_NOT_FOUND));
    }

    /** Tạo hồ sơ bệnh nhân mới tại quầy (bệnh nhân lần đầu đến khám). Chặn trùng số CCCD. */
    @Transactional
    public ReceptionPatientResponse registerPatient(RegisterPatientRequest form) {
        CreatePatientRequest request = new CreatePatientRequest();
        request.setFullName(form.fullName().trim());
        request.setDateOfBirth(form.dateOfBirth());
        request.setGender(form.gender());
        request.setPhone(form.phone().trim());
        request.setIdentityCardNo(blankToNull(form.identityCardNo()));
        request.setEmail(blankToNull(form.email()));
        request.setAddress(blankToNull(form.address()));
        request.setEmergencyContactName(blankToNull(form.emergencyContactName()));
        request.setEmergencyContactPhone(blankToNull(form.emergencyContactPhone()));
        request.setAllergies(blankToNull(form.allergies()));

        String identity = request.getIdentityCardNo();
        if (identity != null) {
            patientRepository.findByIdentityCardNo(identity)
                    .filter(p -> p.getDeletedAt() == null)
                    .ifPresent(p -> {
                        throw new BusinessException(ErrorCode.PATIENT_IDENTITY_EXISTS,
                                "Số CCCD " + identity + " đã có hồ sơ " + p.getPatientCode() + " - " + p.getFullName()
                                        + ". Vui lòng tra cứu và dùng hồ sơ cũ.");
                    });
        }

        PatientResponse created = patientService.createPatient(request);
        auditTrailService.record("REGISTER_PATIENT", "patients", created.getId(), null, Map.of(
                "patientCode", created.getPatientCode(),
                "fullName", created.getFullName(),
                "channel", "RECEPTION_DESK"));
        return getPatient(created.getId());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ReceptionPatientResponse toResponse(Patient p) {
        return new ReceptionPatientResponse(
                p.getId(),
                p.getPatientCode(),
                p.getFullName(),
                p.getDateOfBirth(),
                p.getGender(),
                p.getPhone(),
                p.getIdentityCardNo(),
                p.getEmail(),
                p.getAddress(),
                patientUserLinkRepository.existsByPatientId(p.getId())
        );
    }
}

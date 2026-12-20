package com.clinicmanagement.clinical.service;

import com.clinicmanagement.audit.entity.AuditLog;
import com.clinicmanagement.audit.repository.AuditLogRepository;
import com.clinicmanagement.clinical.dto.DoctorPillarDtos.*;
import com.clinicmanagement.clinical.entity.Encounter;
import com.clinicmanagement.clinical.entity.Prescription;
import com.clinicmanagement.clinical.entity.PrescriptionItem;
import com.clinicmanagement.clinical.repository.EncounterRepository;
import com.clinicmanagement.clinical.repository.PrescriptionItemRepository;
import com.clinicmanagement.clinical.repository.PrescriptionRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.sequence.CodeSequenceService;
import com.clinicmanagement.notification.service.UserNotificationService;
import com.clinicmanagement.inventory.entity.Medicine;
import com.clinicmanagement.inventory.repository.MedicineRepository;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.patient.repository.PatientRepository;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@Transactional
public class ClinicalPrescriptionService {

    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Set<String> IGNORED_ALLERGY_PHRASES = Set.of(
            "khong", "khong co", "chua ghi nhan", "khong ghi nhan", "none", "no", "n/a", "binh thuong"
    );
    private static final Map<String, Set<String>> CROSS_REACTIVITY_GROUPS = Map.of(
            "Nhóm Penicillin / Beta-lactam", Set.of("penicillin", "amoxicillin", "amox", "ampicillin", "augmentin", "cloxacillin", "oxacillin", "beta-lactam", "betalactam"),
            "Nhóm Aspirin / NSAID", Set.of("aspirin", "nsaid", "ibuprofen", "diclofenac", "meloxicam", "naproxen", "piroxicam", "celecoxib", "ketorolac"),
            "Nhóm Cephalosporin", Set.of("cephalosporin", "cefixim", "cefuroxim", "cephalexin", "ceftriaxon", "cefaclor", "cefpodoxim", "cefdinir"),
            "Nhóm Sulfonamide", Set.of("sulfa", "sulfonamide", "sulfamethoxazol", "cotrimoxazol", "biseptol"),
            "Nhóm Macrolide", Set.of("macrolide", "erythromycin", "azithromycin", "clarithromycin")
    );

    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionItemRepository prescriptionItemRepository;
    private final EncounterRepository encounterRepository;
    private final PatientRepository patientRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final MedicineRepository medicineRepository;
    private final AuditLogRepository auditLogRepository;
    private final CodeSequenceService codeSequenceService;
    private UserNotificationService userNotificationService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setUserNotificationService(UserNotificationService userNotificationService) {
        this.userNotificationService = userNotificationService;
    }

    public ClinicalPrescriptionService(
            PrescriptionRepository prescriptionRepository,
            PrescriptionItemRepository prescriptionItemRepository,
            EncounterRepository encounterRepository,
            PatientRepository patientRepository,
            StaffProfileRepository staffProfileRepository,
            MedicineRepository medicineRepository,
            AuditLogRepository auditLogRepository,
            CodeSequenceService codeSequenceService
    ) {
        this.codeSequenceService = codeSequenceService;
        this.prescriptionRepository = prescriptionRepository;
        this.prescriptionItemRepository = prescriptionItemRepository;
        this.encounterRepository = encounterRepository;
        this.patientRepository = patientRepository;
        this.staffProfileRepository = staffProfileRepository;
        this.medicineRepository = medicineRepository;
        this.auditLogRepository = auditLogRepository;
    }

    /**
     * Tạo mới hoặc cập nhật toàn bộ đơn thuốc cho ca khám
     */
    public PrescriptionDto createOrUpdatePrescription(CreatePrescriptionRequest request, String currentUserId, String currentUsername) {
        Encounter encounter = encounterRepository.findByIdAndDeletedAtIsNull(request.encounterId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ENCOUNTER_NOT_FOUND));

        if ("COMPLETED".equalsIgnoreCase(encounter.getStatus())) {
            throw new BusinessException(ErrorCode.ENCOUNTER_ALREADY_COMPLETED, "Ca khám đã hoàn tất và khóa bệnh án, không thể sửa đơn thuốc");
        }

        StaffProfile currentDoctor = staffProfileRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DOCTOR_NOT_FOUND, "Chỉ bác sĩ mới có quyền kê đơn thuốc"));

        if (!encounter.getDoctorId().equals(currentDoctor.getId())) {
            throw new BusinessException(ErrorCode.DATA_OWNERSHIP_VIOLATION, "Bác sĩ chỉ được kê đơn cho lượt khám do mình phụ trách");
        }

        StaffProfile doctor = currentDoctor;

        Patient patient = patientRepository.findByIdAndDeletedAtIsNull(encounter.getPatientId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PATIENT_NOT_FOUND));

        Prescription prescription = prescriptionRepository.findByEncounterIdAndDeletedAtIsNull(encounter.getId())
                .orElseGet(() -> {
                    Prescription p = new Prescription();
                    p.setPrescriptionCode(generatePrescriptionCode());
                    p.setEncounterId(encounter.getId());
                    p.setPatientId(patient.getId());
                    p.setDoctorId(doctor.getId());
                    return p;
                });

        prescription.setDiagnosis(request.diagnosis() != null ? request.diagnosis() : encounter.getDiagnosis());
        prescription.setAdvice(request.advice());
        prescription.setStatus("ACTIVE");
        prescription.setCreatedBy(currentUsername);

        // Xóa các thuốc cũ trong đơn (nếu cập nhật)
        prescription.getItems().clear();

        // Thêm danh mục thuốc mới
        for (PrescriptionItemRequest itemReq : request.items()) {
            Medicine med = medicineRepository.findById(itemReq.medicineId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.MEDICINE_NOT_FOUND, "Không tìm thấy thuốc với ID: " + itemReq.medicineId()));

            PrescriptionItem item = new PrescriptionItem();
            item.setMedicineId(med.getId());
            item.setMedicineName(med.getName());
            item.setUnit(med.getUnit());
            item.setQuantity(itemReq.quantity());
            item.setMorningDose(itemReq.morningDose());
            item.setNoonDose(itemReq.noonDose());
            item.setEveningDose(itemReq.eveningDose());
            item.setNightDose(itemReq.nightDose());
            item.setUsageTiming(itemReq.usageTiming() != null ? itemReq.usageTiming() : "Sau ăn 30 phút");
            item.setUsageRoute(itemReq.usageRoute() != null ? itemReq.usageRoute() : "UONG");
            item.setDaysCount(itemReq.daysCount() != null ? itemReq.daysCount() : 5);
            item.setInstructions(itemReq.instructions());

            prescription.addItem(item);
        }

        Prescription saved = prescriptionRepository.save(prescription);

        // Ghi nhận Audit Log
        recordAudit(currentUserId, currentUsername, "CREATE_PRESCRIPTION", "prescriptions", saved.getId(),
                "Kê đơn thuốc " + saved.getPrescriptionCode() + " cho ca khám " + encounter.getEncounterCode());

        if (userNotificationService != null) {
            String patName = patient != null ? patient.getFullName() : "Bệnh nhân";
            String docName = doctor != null ? doctor.getFullName() : "Bác sĩ";
            userNotificationService.notifyRole(
                    "ROLE_PHARMACIST",
                    "PRESCRIPTION_CREATED",
                    UserNotificationService.SEVERITY_INFO,
                    "Đơn thuốc mới từ bác sĩ",
                    docName + " vừa kê đơn " + saved.getPrescriptionCode()
                            + " (" + saved.getItems().size() + " loại thuốc) cho bệnh nhân " + patName + ".",
                    "/pharmacy/dispensing",
                    saved.getId()
            );
        }

        return mapToDto(saved, patient, doctor);
    }

    /**
     * Lấy đơn thuốc theo mã ca khám (Encounter ID)
     */
    @Transactional(readOnly = true)
    public Optional<PrescriptionDto> getPrescriptionByEncounterId(String encounterId) {
        return prescriptionRepository.findByEncounterIdAndDeletedAtIsNull(encounterId)
                .map(p -> {
                    Patient patient = patientRepository.findByIdAndDeletedAtIsNull(p.getPatientId()).orElse(null);
                    StaffProfile doctor = staffProfileRepository.findById(p.getDoctorId()).orElse(null);
                    return mapToDto(p, patient, doctor);
                });
    }

    /**
     * Lấy danh sách các đơn thuốc trước đây của bệnh nhân (phục vụ chức năng Tái Kê Đơn)
     */
    @Transactional(readOnly = true)
    public List<PrescriptionDto> getPastPrescriptionsByPatientId(String patientId) {
        Patient patient = patientRepository.findByIdAndDeletedAtIsNull(patientId).orElse(null);
        return prescriptionRepository.findByPatientIdAndDeletedAtIsNullOrderByCreatedAtDesc(patientId).stream()
                .map(p -> {
                    StaffProfile doctor = staffProfileRepository.findById(p.getDoctorId()).orElse(null);
                    return mapToDto(p, patient, doctor);
                })
                .toList();
    }

    /**
     * Kiểm tra an toàn dị ứng thuốc dựa trên hồ sơ bệnh nhân.
     * Hỗ trợ tách nhiều tác nhân dị ứng, chuẩn hóa tiếng Việt không dấu, đối chiếu 2 chiều theo tên thuốc/hoạt chất
     * và nhận diện dị ứng chéo các nhóm thuốc phổ biến (Penicillin/Beta-lactam, Aspirin/NSAID, Cephalosporin...).
     */
    @Transactional(readOnly = true)
    public AllergyAlertDto checkAllergySafety(String patientId, List<String> medicineIds) {
        Patient patient = patientRepository.findByIdAndDeletedAtIsNull(patientId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PATIENT_NOT_FOUND));

        String allergies = patient.getAllergies();
        List<String> allergenTokens = extractAllergenTokens(allergies);
        if (allergenTokens.isEmpty()) {
            return new AllergyAlertDto(false, "Bệnh nhân không có ghi nhận tiền sử dị ứng thuốc.", List.of());
        }

        Set<String> matchedAlerts = new LinkedHashSet<>();

        for (String medId : medicineIds) {
            medicineRepository.findById(medId).ifPresent(med -> {
                String medNameNorm = normalizeText(med.getName());
                String medGenericNorm = normalizeText(med.getGenericName());
                String combinedMed = (medNameNorm + " " + medGenericNorm).trim();

                String matchedReason = findAllergyMatch(allergenTokens, medNameNorm, medGenericNorm, combinedMed);
                if (matchedReason != null) {
                    String genericInfo = (med.getGenericName() != null && !med.getGenericName().isBlank())
                            ? " (Hoạt chất: " + med.getGenericName() + ")"
                            : "";
                    matchedAlerts.add(med.getName() + genericInfo + " — " + matchedReason);
                }
            });
        }

        if (!matchedAlerts.isEmpty()) {
            return new AllergyAlertDto(
                    true,
                    "CẢNH BÁO NGUY HIỂM: Phát hiện thuốc kê trùng khớp hoặc dị ứng chéo với tiền sử dị ứng của bệnh nhân (" + allergies + ")!",
                    new ArrayList<>(matchedAlerts)
            );
        }

        return new AllergyAlertDto(false, "An toàn: Không phát hiện xung đột dị ứng.", List.of());
    }

    private List<String> extractAllergenTokens(String rawAllergies) {
        if (rawAllergies == null || rawAllergies.isBlank()) {
            return List.of();
        }
        String normalizedFull = normalizeText(rawAllergies);
        if (IGNORED_ALLERGY_PHRASES.contains(normalizedFull)) {
            return List.of();
        }
        String[] segments = rawAllergies.split("[,;/\\n+|]+");
        List<String> tokens = new ArrayList<>();
        for (String seg : segments) {
            String cleaned = normalizeText(seg)
                    .replaceAll("\\b(di ung|tien su|khang sinh|nhom thuoc|thuoc|nhom|bi|voi|co|cac loai)\\b", " ")
                    .replaceAll("[^a-z0-9\\s-]", " ")
                    .replaceAll("\\s+", " ")
                    .trim();
            if (cleaned.length() >= 3 && !IGNORED_ALLERGY_PHRASES.contains(cleaned)) {
                tokens.add(cleaned);
                for (String word : cleaned.split("\\s+")) {
                    if (word.length() >= 4 && !tokens.contains(word)) {
                        tokens.add(word);
                    }
                }
            }
        }
        return tokens;
    }

    private String findAllergyMatch(List<String> allergenTokens, String medNameNorm, String medGenericNorm, String combinedMed) {
        for (String token : allergenTokens) {
            if ((!medNameNorm.isEmpty() && (medNameNorm.contains(token) || token.contains(medNameNorm)))
                    || (!medGenericNorm.isEmpty() && (medGenericNorm.contains(token) || token.contains(medGenericNorm)))) {
                return "Trùng khớp tác nhân \"" + token + "\"";
            }
        }
        for (Map.Entry<String, Set<String>> group : CROSS_REACTIVITY_GROUPS.entrySet()) {
            boolean allergenInGroup = allergenTokens.stream()
                    .anyMatch(token -> group.getValue().stream().anyMatch(kw -> token.contains(kw) || kw.contains(token)));
            if (!allergenInGroup) {
                continue;
            }
            boolean medInGroup = group.getValue().stream().anyMatch(combinedMed::contains);
            if (medInGroup) {
                return "Nguy cơ dị ứng chéo (" + group.getKey() + ")";
            }
        }
        return null;
    }

    private String normalizeText(String input) {
        if (input == null || input.isBlank()) {
            return "";
        }
        String decomposed = Normalizer.normalize(input, Normalizer.Form.NFD);
        return COMBINING_MARKS.matcher(decomposed)
                .replaceAll("")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .trim();
    }

    private PrescriptionDto mapToDto(Prescription p, Patient patient, StaffProfile doctor) {
        List<PrescriptionItemDto> items = p.getItems().stream()
                .map(item -> new PrescriptionItemDto(
                        item.getId(),
                        item.getMedicineId(),
                        item.getMedicineName(),
                        item.getUnit(),
                        item.getQuantity(),
                        item.getMorningDose(),
                        item.getNoonDose(),
                        item.getEveningDose(),
                        item.getNightDose(),
                        item.getUsageTiming(),
                        item.getUsageRoute(),
                        item.getDaysCount(),
                        item.getInstructions()
                ))
                .toList();

        return new PrescriptionDto(
                p.getId(),
                p.getPrescriptionCode(),
                p.getEncounterId(),
                p.getPatientId(),
                patient != null ? patient.getFullName() : "",
                patient != null ? patient.getPatientCode() : "",
                patient != null ? patient.getPhone() : "",
                patient != null ? patient.getGender() : "",
                patient != null && patient.getDateOfBirth() != null ? patient.getDateOfBirth().toString() : "",
                p.getDoctorId(),
                doctor != null ? doctor.getFullName() : "",
                doctor != null ? doctor.getStaffCode() : "",
                p.getDiagnosis(),
                p.getAdvice(),
                p.getStatus(),
                p.getCreatedAt(),
                items
        );
    }

    private String generatePrescriptionCode() {
        String dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        return codeSequenceService.nextCode("DT-" + dateStr + "-", 3, prescriptionRepository::existsByPrescriptionCode);
    }

    private void recordAudit(String userId, String username, String action, String entityName, String entityId, String detail) {
        AuditLog log = new AuditLog();
        log.setUserId(userId);
        log.setUsername(username != null ? username : "doctor");
        log.setRoleName("ROLE_DOCTOR");
        log.setAction(action);
        log.setEntityName(entityName);
        log.setEntityId(entityId);
        // Cột audit_logs.new_values có kiểu JSON: phải ghi JSON hợp lệ, không ghi chuỗi thường
        log.setNewValues(JsonText.wrap("detail", detail));
        auditLogRepository.save(log);
    }
}

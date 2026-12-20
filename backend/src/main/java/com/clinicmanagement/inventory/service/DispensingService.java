package com.clinicmanagement.inventory.service;

import com.clinicmanagement.billing.dto.EncounterBillingDtos.EncounterPaymentStatusResponse;
import com.clinicmanagement.billing.service.InvoiceService;
import com.clinicmanagement.clinical.dto.DoctorPillarDtos.AllergyAlertDto;
import com.clinicmanagement.clinical.entity.Prescription;
import com.clinicmanagement.clinical.entity.PrescriptionItem;
import com.clinicmanagement.clinical.service.ClinicalPrescriptionService;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.common.sequence.CodeSequenceService;
import com.clinicmanagement.notification.service.UserNotificationService;
import com.clinicmanagement.patient.repository.PatientUserLinkRepository;
import com.clinicmanagement.inventory.dto.DispensingDtos.*;
import com.clinicmanagement.inventory.dto.PharmacyDtos.FefoAllocationLine;
import com.clinicmanagement.inventory.dto.PharmacyDtos.FefoPreviewResponse;
import com.clinicmanagement.inventory.entity.*;
import com.clinicmanagement.inventory.repository.DispensationRepository;
import com.clinicmanagement.inventory.repository.DispensingPrescriptionRepository;
import com.clinicmanagement.inventory.repository.MedicineBatchRepository;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.staff.entity.StaffProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Cấp phát thuốc theo đơn (quầy Dược).
 * <ul>
 *   <li>Chỉ cấp phát đơn ở trạng thái ACTIVE của lượt khám đã hoàn tất (bệnh án đã khóa, đơn không còn thay đổi).</li>
 *   <li>Khóa dòng đơn thuốc + ràng buộc UNIQUE(prescription_id) chống cấp phát trùng.</li>
 *   <li>Xuất kho từng thuốc theo FEFO trong cùng 1 transaction: thiếu bất kỳ thuốc nào thì hoàn tác toàn bộ.</li>
 *   <li>Đơn có thuốc trùng tiền sử dị ứng phải được dược sĩ xác nhận đã trao đổi với bác sĩ.</li>
 *   <li>Lượt khám phải có hóa đơn và đã thanh toán đủ tại quầy Thu ngân.</li>
 * </ul>
 * Hóa đơn (invoice_items) chưa có dòng thuốc nên chỉ kiểm tra được phí khám và cận lâm sàng, chưa gồm tiền thuốc.
 */
@Service
public class DispensingService {

    private static final Logger log = LoggerFactory.getLogger(DispensingService.class);

    static final String RX_ACTIVE = "ACTIVE";
    static final String RX_DISPENSED = "DISPENSED";
    static final String RX_CANCELLED = "CANCELLED";
    static final String ENCOUNTER_COMPLETED = "COMPLETED";

    private final DispensingPrescriptionRepository prescriptionRepository;
    private final DispensationRepository dispensationRepository;
    private final MedicineBatchRepository batchRepository;
    private final StockService stockService;
    private final ClinicalPrescriptionService clinicalPrescriptionService;
    private final InvoiceService invoiceService;
    private final PharmacyMapper mapper;
    private final PharmacyAuditService auditService;
    private final CodeSequenceService codeSequenceService;
    private final Clock clock;
    private UserNotificationService userNotificationService;
    private PatientUserLinkRepository patientUserLinkRepository;

    @Autowired(required = false)
    public void setNotificationDependencies(
            UserNotificationService userNotificationService,
            PatientUserLinkRepository patientUserLinkRepository
    ) {
        this.userNotificationService = userNotificationService;
        this.patientUserLinkRepository = patientUserLinkRepository;
    }

    @Autowired
    public DispensingService(DispensingPrescriptionRepository prescriptionRepository,
                             DispensationRepository dispensationRepository,
                             MedicineBatchRepository batchRepository,
                             StockService stockService,
                             ClinicalPrescriptionService clinicalPrescriptionService,
                             InvoiceService invoiceService,
                             PharmacyMapper mapper,
                             PharmacyAuditService auditService,
                             CodeSequenceService codeSequenceService) {
        this(prescriptionRepository, dispensationRepository, batchRepository, stockService,
                clinicalPrescriptionService, invoiceService, mapper, auditService, codeSequenceService,
                Clock.system(PharmacyMapper.CLINIC_ZONE));
    }

    DispensingService(DispensingPrescriptionRepository prescriptionRepository,
                      DispensationRepository dispensationRepository,
                      MedicineBatchRepository batchRepository,
                      StockService stockService,
                      ClinicalPrescriptionService clinicalPrescriptionService,
                      InvoiceService invoiceService,
                      PharmacyMapper mapper,
                      PharmacyAuditService auditService,
                      CodeSequenceService codeSequenceService,
                      Clock clock) {
        this.prescriptionRepository = prescriptionRepository;
        this.dispensationRepository = dispensationRepository;
        this.batchRepository = batchRepository;
        this.stockService = stockService;
        this.clinicalPrescriptionService = clinicalPrescriptionService;
        this.invoiceService = invoiceService;
        this.mapper = mapper;
        this.auditService = auditService;
        this.codeSequenceService = codeSequenceService;
        this.clock = clock;
    }

    // ==================== HÀNG CHỜ / LỊCH SỬ ====================

    @Transactional(readOnly = true)
    public PageResponse<DispensingQueueItem> searchQueue(String status, String keyword, Pageable pageable) {
        String rxStatus = RX_DISPENSED.equalsIgnoreCase(status) ? RX_DISPENSED : RX_ACTIVE;
        String kw = keyword == null || keyword.isBlank() ? null : "%" + keyword.trim().toLowerCase() + "%";
        Page<Prescription> page = prescriptionRepository.searchQueue(rxStatus, kw, pageable);
        List<Prescription> rows = page.getContent();

        Map<String, Patient> patients = patientsById(rows.stream().map(Prescription::getPatientId).toList());
        Map<String, String> doctors = doctorNames(rows.stream().map(Prescription::getDoctorId).toList());
        Map<String, Dispensation> dispensations = rows.isEmpty() ? Map.of()
                : dispensationRepository.findByPrescriptionIdIn(rows.stream().map(Prescription::getId).toList()).stream()
                .collect(Collectors.toMap(Dispensation::getPrescriptionId, Function.identity()));

        return PageResponse.from(page.map(p -> {
            Patient pt = patients.get(p.getPatientId());
            Dispensation d = dispensations.get(p.getId());
            return new DispensingQueueItem(
                    p.getId(), p.getPrescriptionCode(), p.getStatus(), p.getCreatedAt(), p.getDiagnosis(),
                    p.getPatientId(),
                    pt != null ? pt.getFullName() : null,
                    pt != null ? pt.getPatientCode() : null,
                    doctors.get(p.getDoctorId()),
                    p.getItems().size(),
                    d != null ? d.getDispenseCode() : null,
                    d != null ? d.getDispensedAt() : null);
        }));
    }

    public long countPending() {
        return prescriptionRepository.countPendingDispensing();
    }

    // ==================== CHI TIẾT ĐƠN ====================

    @Transactional(readOnly = true)
    public DispensingDetailResponse getDetail(String prescriptionId) {
        Prescription p = prescriptionRepository.findActiveById(prescriptionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn thuốc"));
        return buildDetail(p);
    }

    private DispensingDetailResponse buildDetail(Prescription p) {
        Patient patient = patientsById(List.of(p.getPatientId())).get(p.getPatientId());
        String doctorName = doctorNames(List.of(p.getDoctorId())).get(p.getDoctorId());
        String encounterStatus = prescriptionRepository.findEncounterStatus(p.getEncounterId()).orElse(null);
        List<PrescriptionItem> items = sortedItems(p);

        AllergyAlertDto allergy = items.isEmpty()
                ? new AllergyAlertDto(false, null, List.of())
                : clinicalPrescriptionService.checkAllergySafety(p.getPatientId(),
                items.stream().map(PrescriptionItem::getMedicineId).distinct().toList());

        Optional<Dispensation> dispensation = dispensationRepository.findByPrescriptionId(p.getId());
        boolean pending = RX_ACTIVE.equals(p.getStatus()) && dispensation.isEmpty();

        List<DispensingLine> lines = pending ? previewLines(items) : plainLines(items);
        BigDecimal estimatedTotal = lines.stream()
                .map(DispensingLine::estimatedAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String blockingReason = blockingReason(p, encounterStatus, dispensation.isPresent(), lines);

        return new DispensingDetailResponse(
                p.getId(), p.getPrescriptionCode(), p.getStatus(), p.getCreatedAt(),
                p.getDiagnosis(), p.getAdvice(), doctorName,
                p.getPatientId(),
                patient != null ? patient.getFullName() : null,
                patient != null ? patient.getPatientCode() : null,
                patient != null ? patient.getDateOfBirth() : null,
                patient != null ? patient.getGender() : null,
                patient != null ? patient.getAllergies() : null,
                allergy.hasAllergyRisk(),
                allergy.warningMessage(),
                allergy.matchedAllergens() != null ? allergy.matchedAllergens() : List.of(),
                lines,
                estimatedTotal,
                blockingReason == null,
                blockingReason,
                dispensation.map(this::toSummary).orElse(null));
    }

    /** Lý do không thể cấp phát (null = có thể cấp phát). */
    private String blockingReason(Prescription p, String encounterStatus, boolean alreadyDispensed,
                                  List<DispensingLine> lines) {
        if (alreadyDispensed || RX_DISPENSED.equals(p.getStatus())) return "Đơn thuốc đã được cấp phát";
        if (RX_CANCELLED.equals(p.getStatus())) return "Đơn thuốc đã bị hủy";
        if (!RX_ACTIVE.equals(p.getStatus())) return "Trạng thái đơn thuốc không hợp lệ để cấp phát";
        if (!ENCOUNTER_COMPLETED.equals(encounterStatus)) {
            return "Bác sĩ chưa hoàn tất lượt khám, đơn thuốc còn có thể thay đổi";
        }
        String unpaidReason = unpaidReason(p.getEncounterId());
        if (unpaidReason != null) return unpaidReason;
        if (lines.isEmpty()) return "Đơn thuốc không có thuốc nào";
        List<String> missing = lines.stream().filter(l -> !l.sufficient()).map(DispensingLine::medicineName).toList();
        if (!missing.isEmpty()) return "Không đủ tồn kho còn hạn dùng: " + String.join(", ", missing);
        return null;
    }

    /** Lượt khám chưa lập hóa đơn hoặc còn hóa đơn chưa thu thì chưa được nhận thuốc (null = đã thanh toán đủ). */
    private String unpaidReason(String encounterId) {
        EncounterPaymentStatusResponse payment = invoiceService.getEncounterPaymentStatus(encounterId);
        if (payment.fullyPaid()) return null;
        return payment.invoices().isEmpty()
                ? "Lượt khám chưa được lập hóa đơn. Vui lòng hướng dẫn bệnh nhân đến quầy Thu ngân"
                : "Bệnh nhân còn " + payment.unpaidInvoiceCount()
                + " hóa đơn chưa thanh toán. Vui lòng hướng dẫn bệnh nhân đến quầy Thu ngân";
    }

    /** Xem trước phân bổ lô FEFO cho từng dòng, có tính đến cùng một thuốc xuất hiện nhiều dòng. */
    private List<DispensingLine> previewLines(List<PrescriptionItem> items) {
        Map<String, Integer> requiredByMedicine = new HashMap<>();
        for (PrescriptionItem i : items) {
            requiredByMedicine.merge(i.getMedicineId(), safeQty(i), Integer::sum);
        }
        Map<String, Medicine> medicines = mapper.medicinesById(requiredByMedicine.keySet());

        List<DispensingLine> lines = new ArrayList<>();
        for (PrescriptionItem i : items) {
            int qty = safeQty(i);
            FefoPreviewResponse preview = qty > 0 && medicines.containsKey(i.getMedicineId())
                    ? stockService.previewFefo(i.getMedicineId(), qty)
                    : null;
            int available = preview != null ? preview.availableQuantity() : 0;
            boolean sufficient = qty > 0 && available >= requiredByMedicine.get(i.getMedicineId());
            List<FefoAllocationLine> allocations = preview != null ? preview.allocations() : List.of();
            lines.add(toLine(i, available, sufficient, allocations,
                    estimateAmount(allocations, medicines.get(i.getMedicineId()))));
        }
        return lines;
    }

    private List<DispensingLine> plainLines(List<PrescriptionItem> items) {
        return items.stream().map(i -> toLine(i, 0, true, List.of(), null)).toList();
    }

    private BigDecimal estimateAmount(List<FefoAllocationLine> allocations, Medicine medicine) {
        if (allocations.isEmpty()) return BigDecimal.ZERO;
        Map<String, MedicineBatch> batches = batchRepository.findAllById(
                        allocations.stream().map(FefoAllocationLine::batchId).toList()).stream()
                .collect(Collectors.toMap(MedicineBatch::getId, Function.identity()));
        return allocations.stream()
                .map(a -> unitPrice(batches.get(a.batchId()), medicine).multiply(BigDecimal.valueOf(a.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static DispensingLine toLine(PrescriptionItem i, int available, boolean sufficient,
                                         List<FefoAllocationLine> allocations, BigDecimal amount) {
        return new DispensingLine(
                i.getId(), i.getMedicineId(), i.getMedicineName(), i.getUnit(), safeQty(i),
                i.getMorningDose(), i.getNoonDose(), i.getEveningDose(), i.getNightDose(),
                i.getUsageTiming(), i.getUsageRoute(), i.getDaysCount(), i.getInstructions(),
                available, sufficient, allocations, amount);
    }

    // ==================== CẤP PHÁT ====================

    @Transactional
    public DispensingDetailResponse dispense(String prescriptionId, DispenseRequest request, String userId) {
        // 1. Khóa đơn thuốc trước mọi lần đọc khác
        String lockedStatus = prescriptionRepository.lockStatusForUpdate(prescriptionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn thuốc"));
        if (RX_DISPENSED.equals(lockedStatus) || dispensationRepository.existsByPrescriptionId(prescriptionId)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Đơn thuốc đã được cấp phát trước đó");
        }
        if (!RX_ACTIVE.equals(lockedStatus)) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    RX_CANCELLED.equals(lockedStatus) ? "Đơn thuốc đã bị hủy, không thể cấp phát"
                            : "Trạng thái đơn thuốc không hợp lệ để cấp phát");
        }

        Prescription p = prescriptionRepository.findActiveById(prescriptionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn thuốc"));
        String encounterStatus = prescriptionRepository.findEncounterStatus(p.getEncounterId()).orElse(null);
        if (!ENCOUNTER_COMPLETED.equals(encounterStatus)) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Bác sĩ chưa hoàn tất lượt khám, đơn thuốc còn có thể thay đổi nên chưa thể cấp phát");
        }
        String unpaidReason = unpaidReason(p.getEncounterId());
        if (unpaidReason != null) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, unpaidReason);
        }

        List<PrescriptionItem> items = sortedItems(p);
        if (items.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Đơn thuốc không có thuốc nào để cấp phát");
        }
        for (PrescriptionItem i : items) {
            if (safeQty(i) <= 0) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST,
                        "Thuốc " + i.getMedicineName() + " có số lượng kê không hợp lệ");
            }
        }

        // 2. An toàn dị ứng
        AllergyAlertDto allergy = clinicalPrescriptionService.checkAllergySafety(p.getPatientId(),
                items.stream().map(PrescriptionItem::getMedicineId).distinct().toList());
        boolean confirmAllergy = request != null && request.confirmAllergyWarning();
        if (allergy.hasAllergyRisk() && !confirmAllergy) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "Đơn có thuốc trùng tiền sử dị ứng của bệnh nhân (" + String.join(", ", allergy.matchedAllergens())
                            + "). Vui lòng trao đổi với bác sĩ kê đơn và xác nhận trước khi cấp phát");
        }

        // 3. Xuất kho FEFO cho từng dòng (thứ tự theo medicineId để khóa nhất quán, tránh deadlock)
        Instant now = clock.instant();
        Dispensation d = new Dispensation();
        d.setDispenseCode(generateCode());
        d.setPrescriptionId(p.getId());
        d.setEncounterId(p.getEncounterId());
        d.setPatientId(p.getPatientId());
        d.setAllergyWarningAcknowledged(allergy.hasAllergyRisk() && confirmAllergy);
        d.setNotes(SupplierService.blankToNull(request != null ? request.notes() : null));
        d.setDispensedAt(now);
        d.setDispensedBy(userId);
        d.setCreatedBy(userId);
        d.setUpdatedBy(userId);

        Map<String, Medicine> medicines = mapper.medicinesById(items.stream().map(PrescriptionItem::getMedicineId).toList());
        String reason = "Cấp phát theo đơn " + p.getPrescriptionCode();
        BigDecimal total = BigDecimal.ZERO;
        List<Map<String, Object>> auditLines = new ArrayList<>();

        for (PrescriptionItem i : items) {
            List<FefoAllocationLine> allocations = stockService.deductFefo(i.getMedicineId(), safeQty(i),
                    InventoryTransaction.REF_PRESCRIPTION, p.getId(), reason, userId);
            Map<String, MedicineBatch> batches = batchRepository.findAllById(
                            allocations.stream().map(FefoAllocationLine::batchId).toList()).stream()
                    .collect(Collectors.toMap(MedicineBatch::getId, Function.identity()));
            Medicine medicine = medicines.get(i.getMedicineId());

            for (FefoAllocationLine a : allocations) {
                BigDecimal price = unitPrice(batches.get(a.batchId()), medicine);
                BigDecimal amount = price.multiply(BigDecimal.valueOf(a.quantity()));
                DispensationItem di = new DispensationItem();
                di.setPrescriptionItemId(i.getId());
                di.setMedicineId(i.getMedicineId());
                di.setMedicineName(i.getMedicineName());
                di.setUnit(i.getUnit());
                di.setBatchId(a.batchId());
                di.setBatchCode(a.batchCode());
                di.setExpiryDate(a.expiryDate());
                di.setQuantity(a.quantity());
                di.setUnitPrice(price);
                di.setAmount(amount);
                d.addItem(di);
                total = total.add(amount);
                auditLines.add(Map.of("medicine", i.getMedicineName(), "batch", a.batchCode(), "quantity", a.quantity()));
            }
        }
        d.setTotalAmount(total);
        dispensationRepository.save(d);

        // 4. Chuyển trạng thái đơn thuốc
        p.setStatus(RX_DISPENSED);

        auditService.record("DISPENSE_PRESCRIPTION", "prescriptions", p.getId(),
                Map.of("status", RX_ACTIVE),
                Map.of("status", RX_DISPENSED, "dispenseCode", d.getDispenseCode(), "totalAmount", total,
                        "allergyWarningAcknowledged", d.isAllergyWarningAcknowledged(), "lines", auditLines));
        log.info("Cấp phát đơn [{}] -> phiếu [{}], {} dòng lô, tổng {}", p.getPrescriptionCode(),
                d.getDispenseCode(), d.getItems().size(), total);

        if (userNotificationService != null && patientUserLinkRepository != null) {
            patientUserLinkRepository.findByPatientId(p.getPatientId()).ifPresent(link ->
                    userNotificationService.notifyUser(
                            link.getUserId(),
                            "PRESCRIPTION_DISPENSED",
                            UserNotificationService.SEVERITY_SUCCESS,
                            "Đơn thuốc đã được cấp phát",
                            "Đơn thuốc " + p.getPrescriptionCode() + " (phiếu " + d.getDispenseCode()
                                    + ") đã được Nhà thuốc phòng khám cấp phát đầy đủ.",
                            "/portal/prescriptions",
                            d.getId()
                    ));
        }

        return buildDetail(p);
    }

    // ==================== TIỆN ÍCH ====================

    private DispensationSummary toSummary(Dispensation d) {
        String by = d.getDispensedBy() != null ? mapper.staffNamesByUserId(List.of(d.getDispensedBy())).get(d.getDispensedBy()) : null;
        List<DispensedBatchLine> items = d.getItems().stream()
                .sorted(Comparator.comparing(DispensationItem::getMedicineName).thenComparing(DispensationItem::getExpiryDate))
                .map(i -> new DispensedBatchLine(i.getMedicineId(), i.getMedicineName(), i.getUnit(), i.getBatchCode(),
                        i.getExpiryDate(), i.getQuantity(), i.getUnitPrice(), i.getAmount()))
                .toList();
        return new DispensationSummary(d.getId(), d.getDispenseCode(), d.getDispensedAt(), by, d.getTotalAmount(),
                d.isAllergyWarningAcknowledged(), d.getNotes(), items);
    }

    /** Giá bán: ưu tiên giá bán của lô, nếu không có thì lấy giá bán trong danh mục thuốc. */
    static BigDecimal unitPrice(MedicineBatch batch, Medicine medicine) {
        if (batch != null && batch.getSalePrice() != null) return batch.getSalePrice();
        if (medicine != null && medicine.getUnitPrice() != null) return medicine.getUnitPrice();
        return BigDecimal.ZERO;
    }

    private static int safeQty(PrescriptionItem i) {
        return i.getQuantity() != null ? i.getQuantity() : 0;
    }

    private static List<PrescriptionItem> sortedItems(Prescription p) {
        return p.getItems().stream()
                .sorted(Comparator.comparing(PrescriptionItem::getMedicineId, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(PrescriptionItem::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private Map<String, Patient> patientsById(Collection<String> ids) {
        Set<String> distinct = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (distinct.isEmpty()) return Map.of();
        return prescriptionRepository.findPatients(distinct).stream()
                .collect(Collectors.toMap(Patient::getId, Function.identity()));
    }

    private Map<String, String> doctorNames(Collection<String> staffIds) {
        Set<String> distinct = staffIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (distinct.isEmpty()) return Map.of();
        return prescriptionRepository.findStaffProfiles(distinct).stream()
                .collect(Collectors.toMap(StaffProfile::getId, StaffProfile::getFullName, (a, b) -> a));
    }

    private String generateCode() {
        String prefix = "CP-" + LocalDate.now(clock).format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        return codeSequenceService.nextCode(prefix, 3, dispensationRepository::existsByDispenseCode);
    }
}

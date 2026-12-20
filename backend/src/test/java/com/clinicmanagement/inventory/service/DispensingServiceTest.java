package com.clinicmanagement.inventory.service;

import com.clinicmanagement.billing.dto.EncounterBillingDtos.EncounterPaymentStatusResponse;
import com.clinicmanagement.billing.dto.EncounterBillingDtos.InvoiceBrief;
import com.clinicmanagement.billing.service.InvoiceService;
import com.clinicmanagement.clinical.dto.DoctorPillarDtos.AllergyAlertDto;
import com.clinicmanagement.clinical.entity.Prescription;
import com.clinicmanagement.clinical.entity.PrescriptionItem;
import com.clinicmanagement.clinical.service.ClinicalPrescriptionService;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.sequence.CodeSequenceService;
import com.clinicmanagement.inventory.dto.DispensingDtos.DispenseRequest;
import com.clinicmanagement.inventory.dto.PharmacyDtos.FefoAllocationLine;
import com.clinicmanagement.inventory.entity.Dispensation;
import com.clinicmanagement.inventory.entity.DispensationItem;
import com.clinicmanagement.inventory.entity.InventoryTransaction;
import com.clinicmanagement.inventory.entity.Medicine;
import com.clinicmanagement.inventory.entity.MedicineBatch;
import com.clinicmanagement.inventory.repository.DispensationRepository;
import com.clinicmanagement.inventory.repository.DispensingPrescriptionRepository;
import com.clinicmanagement.inventory.repository.MedicineBatchRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DispensingServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    private static final String RX_ID = "rx-1";
    private static final String PHARMACIST = "user-pharmacist";

    @Mock DispensingPrescriptionRepository prescriptionRepository;
    @Mock DispensationRepository dispensationRepository;
    @Mock MedicineBatchRepository batchRepository;
    @Mock StockService stockService;
    @Mock ClinicalPrescriptionService clinicalPrescriptionService;
    @Mock InvoiceService invoiceService;
    @Mock PharmacyMapper mapper;
    @Mock PharmacyAuditService auditService;
    @Mock CodeSequenceService codeSequenceService;

    private DispensingService service;
    private Prescription prescription;
    private final Map<String, MedicineBatch> batches = new HashMap<>();
    private final List<Dispensation> saved = new ArrayList<>();

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZONE).plusHours(9).toInstant(), ZONE);
        when(codeSequenceService.nextCode(anyString(), anyInt(), any()))
                .thenAnswer(inv -> inv.getArgument(0, String.class) + "001");
        service = new DispensingService(prescriptionRepository, dispensationRepository, batchRepository, stockService,
                clinicalPrescriptionService, invoiceService, mapper, auditService, codeSequenceService, clock);

        // Đơn: thuốc B (6 viên) đứng trước thuốc A (10 viên) để kiểm tra thứ tự khóa theo medicineId
        prescription = new Prescription();
        prescription.setId(RX_ID);
        prescription.setPrescriptionCode("DT-20261214-001");
        prescription.setEncounterId("enc-1");
        prescription.setPatientId("patient-1");
        prescription.setDoctorId("doctor-1");
        prescription.setStatus("ACTIVE");
        prescription.addItem(item("item-b", "med-b", "Thuốc B", 6));
        prescription.addItem(item("item-a", "med-a", "Thuốc A", 10));

        Medicine medA = medicine("med-a", "1000");
        Medicine medB = medicine("med-b", "2500");
        when(mapper.medicinesById(anyCollection())).thenReturn(Map.of("med-a", medA, "med-b", medB));
        when(mapper.staffNamesByUserId(anyCollection())).thenReturn(Map.of(PHARMACIST, "Dược sĩ Nam"));

        when(prescriptionRepository.lockStatusForUpdate(RX_ID)).thenReturn(Optional.of("ACTIVE"));
        when(prescriptionRepository.findActiveById(RX_ID)).thenReturn(Optional.of(prescription));
        when(prescriptionRepository.findEncounterStatus("enc-1")).thenReturn(Optional.of("COMPLETED"));
        when(invoiceService.getEncounterPaymentStatus("enc-1")).thenReturn(payment(true, "PAID"));
        when(prescriptionRepository.findPatients(anyCollection())).thenReturn(List.of());
        when(prescriptionRepository.findStaffProfiles(anyCollection())).thenReturn(List.of());
        when(clinicalPrescriptionService.checkAllergySafety(eq("patient-1"), anyList()))
                .thenReturn(new AllergyAlertDto(false, "An toàn", List.of()));

        when(dispensationRepository.existsByPrescriptionId(RX_ID)).thenReturn(false);
        when(dispensationRepository.countByDispenseCodeStartingWith(anyString())).thenReturn(0L);
        when(dispensationRepository.existsByDispenseCode(anyString())).thenReturn(false);
        when(dispensationRepository.save(any(Dispensation.class))).thenAnswer(inv -> {
            saved.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        when(dispensationRepository.findByPrescriptionId(RX_ID))
                .thenAnswer(inv -> saved.isEmpty() ? Optional.empty() : Optional.of(saved.get(0)));

        // Thuốc A lấy từ 2 lô (lô cận hạn trước, có giá bán riêng); thuốc B 1 lô không có giá bán lô
        batches.put("batch-a1", batch("batch-a1", "A-OLD", "1200"));
        batches.put("batch-a2", batch("batch-a2", "A-NEW", null));
        batches.put("batch-b1", batch("batch-b1", "B-01", null));
        when(batchRepository.findAllById(anyIterable())).thenAnswer(inv -> {
            List<MedicineBatch> result = new ArrayList<>();
            for (Object id : (Iterable<?>) inv.getArgument(0)) result.add(batches.get(id));
            return result;
        });
        when(stockService.deductFefo(eq("med-a"), eq(10), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(List.of(
                        new FefoAllocationLine("batch-a1", "A-OLD", TODAY.plusDays(30), 4),
                        new FefoAllocationLine("batch-a2", "A-NEW", TODAY.plusDays(400), 6)));
        when(stockService.deductFefo(eq("med-b"), eq(6), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(List.of(new FefoAllocationLine("batch-b1", "B-01", TODAY.plusDays(200), 6)));
    }

    /** Không truyền trạng thái hóa đơn nào = lượt khám chưa lập hóa đơn. */
    private static EncounterPaymentStatusResponse payment(boolean fullyPaid, String... invoiceStatuses) {
        List<InvoiceBrief> invoices = Arrays.stream(invoiceStatuses)
                .map(s -> new InvoiceBrief("inv-" + s, "HD-" + s, s, new BigDecimal("150000"))).toList();
        int unpaid = (int) invoices.stream().filter(i -> "UNPAID".equals(i.status())).count();
        return new EncounterPaymentStatusResponse("enc-1", fullyPaid, unpaid,
                new BigDecimal("150000").multiply(BigDecimal.valueOf(unpaid)), invoices);
    }

    private static PrescriptionItem item(String id, String medicineId, String name, int qty) {
        PrescriptionItem i = new PrescriptionItem();
        i.setId(id);
        i.setMedicineId(medicineId);
        i.setMedicineName(name);
        i.setUnit("VIEN");
        i.setQuantity(qty);
        return i;
    }

    private static Medicine medicine(String id, String unitPrice) {
        Medicine m = new Medicine();
        m.setId(id);
        m.setUnitPrice(new BigDecimal(unitPrice));
        return m;
    }

    private static MedicineBatch batch(String id, String code, String salePrice) {
        MedicineBatch b = new MedicineBatch();
        b.setId(id);
        b.setBatchCode(code);
        b.setSalePrice(salePrice != null ? new BigDecimal(salePrice) : null);
        return b;
    }

    @Test
    void dispense_deductsEveryLineByFefo_recordsBatches_andMarksPrescriptionDispensed() {
        service.dispense(RX_ID, new DispenseRequest(false, "Đã dặn uống sau ăn"), PHARMACIST);

        InOrder order = inOrder(stockService);
        order.verify(stockService).deductFefo(eq("med-a"), eq(10), eq(InventoryTransaction.REF_PRESCRIPTION),
                eq(RX_ID), anyString(), eq(PHARMACIST));
        order.verify(stockService).deductFefo(eq("med-b"), eq(6), eq(InventoryTransaction.REF_PRESCRIPTION),
                eq(RX_ID), anyString(), eq(PHARMACIST));

        assertThat(saved).hasSize(1);
        Dispensation d = saved.get(0);
        assertThat(d.getDispenseCode()).isEqualTo("CP-20261214-001");
        assertThat(d.getPrescriptionId()).isEqualTo(RX_ID);
        assertThat(d.getDispensedBy()).isEqualTo(PHARMACIST);
        assertThat(d.getNotes()).isEqualTo("Đã dặn uống sau ăn");
        assertThat(d.getItems()).extracting(DispensationItem::getBatchCode).containsExactly("A-OLD", "A-NEW", "B-01");
        // Giá: lô A-OLD có giá bán riêng 1200; lô không có giá dùng giá danh mục (A 1000, B 2500)
        assertThat(d.getItems()).extracting(DispensationItem::getAmount).containsExactly(
                new BigDecimal("4800"), new BigDecimal("6000"), new BigDecimal("15000"));
        assertThat(d.getTotalAmount()).isEqualByComparingTo("25800");
        assertThat(prescription.getStatus()).isEqualTo("DISPENSED");
        verify(auditService).record(eq("DISPENSE_PRESCRIPTION"), eq("prescriptions"), eq(RX_ID), any(), any());
    }

    @Test
    void dispense_alreadyDispensedPrescription_isRejected() {
        when(prescriptionRepository.lockStatusForUpdate(RX_ID)).thenReturn(Optional.of("DISPENSED"));

        assertThatThrownBy(() -> service.dispense(RX_ID, new DispenseRequest(false, null), PHARMACIST))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        verifyNoInteractions(stockService);
        verify(dispensationRepository, never()).save(any());
    }

    @Test
    void dispense_whenEncounterNotCompleted_isRejected() {
        when(prescriptionRepository.findEncounterStatus("enc-1")).thenReturn(Optional.of("IN_PROGRESS"));

        assertThatThrownBy(() -> service.dispense(RX_ID, new DispenseRequest(false, null), PHARMACIST))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
        verifyNoInteractions(stockService);
        assertThat(prescription.getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void dispense_whenInvoiceUnpaid_isRejectedAndStockUntouched() {
        when(invoiceService.getEncounterPaymentStatus("enc-1")).thenReturn(payment(false, "PAID", "UNPAID"));

        assertThatThrownBy(() -> service.dispense(RX_ID, new DispenseRequest(false, null), PHARMACIST))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("1 hóa đơn chưa thanh toán")
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
        verifyNoInteractions(stockService);
        verify(dispensationRepository, never()).save(any());
        assertThat(prescription.getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void dispense_whenEncounterNotBilled_isRejected() {
        when(invoiceService.getEncounterPaymentStatus("enc-1")).thenReturn(payment(false));

        assertThatThrownBy(() -> service.dispense(RX_ID, new DispenseRequest(false, null), PHARMACIST))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("chưa được lập hóa đơn");
        verifyNoInteractions(stockService);
    }

    @Test
    void dispense_withAllergyRisk_requiresPharmacistConfirmation() {
        when(clinicalPrescriptionService.checkAllergySafety(eq("patient-1"), anyList()))
                .thenReturn(new AllergyAlertDto(true, "Cảnh báo", List.of("Thuốc A (Hoạt chất: X)")));

        assertThatThrownBy(() -> service.dispense(RX_ID, new DispenseRequest(false, null), PHARMACIST))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);
        verifyNoInteractions(stockService);

        service.dispense(RX_ID, new DispenseRequest(true, "Đã hỏi lại bác sĩ"), PHARMACIST);
        assertThat(saved).singleElement().satisfies(d -> assertThat(d.isAllergyWarningAcknowledged()).isTrue());
        assertThat(prescription.getStatus()).isEqualTo("DISPENSED");
    }

    @Test
    void dispense_insufficientStock_propagatesAndKeepsPrescriptionActive() {
        when(stockService.deductFefo(eq("med-b"), eq(6), anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new BusinessException(ErrorCode.INSUFFICIENT_MEDICINE_STOCK, "Thuốc B chỉ còn 2 viên"));

        assertThatThrownBy(() -> service.dispense(RX_ID, new DispenseRequest(false, null), PHARMACIST))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_MEDICINE_STOCK);
        verify(dispensationRepository, never()).save(any());
        assertThat(prescription.getStatus()).isEqualTo("ACTIVE");
    }
}

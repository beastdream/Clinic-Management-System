package com.clinicmanagement.clinical.service;

import com.clinicmanagement.audit.repository.AuditLogRepository;
import com.clinicmanagement.billing.entity.Invoice;
import com.clinicmanagement.billing.repository.InvoiceItemRepository;
import com.clinicmanagement.billing.repository.InvoiceRepository;
import com.clinicmanagement.clinic.entity.ServiceItem;
import com.clinicmanagement.clinic.entity.ServicePrice;
import com.clinicmanagement.clinic.repository.ServiceItemRepository;
import com.clinicmanagement.clinic.repository.ServicePriceRepository;
import com.clinicmanagement.clinical.dto.DoctorPillarDtos.*;
import com.clinicmanagement.clinical.entity.Encounter;
import com.clinicmanagement.clinical.entity.Prescription;
import com.clinicmanagement.clinical.entity.ServiceOrder;
import com.clinicmanagement.clinical.repository.EncounterRepository;
import com.clinicmanagement.clinical.repository.PrescriptionItemRepository;
import com.clinicmanagement.clinical.repository.PrescriptionRepository;
import com.clinicmanagement.clinical.repository.ServiceOrderRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.inventory.entity.Medicine;
import com.clinicmanagement.inventory.repository.MedicineRepository;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.patient.repository.PatientRepository;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClinicalDoctorPillarsTest {

    @Mock com.clinicmanagement.common.sequence.CodeSequenceService codeSequenceService;

    @Mock PrescriptionRepository prescriptionRepository;
    @Mock PrescriptionItemRepository prescriptionItemRepository;
    @Mock ServiceOrderRepository serviceOrderRepository;
    @Mock EncounterRepository encounterRepository;
    @Mock PatientRepository patientRepository;
    @Mock StaffProfileRepository staffProfileRepository;
    @Mock MedicineRepository medicineRepository;
    @Mock ServiceItemRepository serviceItemRepository;
    @Mock ServicePriceRepository servicePriceRepository;
    @Mock InvoiceRepository invoiceRepository;
    @Mock InvoiceItemRepository invoiceItemRepository;
    @Mock AuditLogRepository auditLogRepository;

    ClinicalPrescriptionService prescriptionService;
    ClinicalServiceOrderService serviceOrderService;

    @BeforeEach
    void setUp() {
        prescriptionService = new ClinicalPrescriptionService(
                prescriptionRepository,
                prescriptionItemRepository,
                encounterRepository,
                patientRepository,
                staffProfileRepository,
                medicineRepository,
                auditLogRepository,
                codeSequenceService
        );
        serviceOrderService = new ClinicalServiceOrderService(
                serviceOrderRepository,
                encounterRepository,
                patientRepository,
                staffProfileRepository,
                serviceItemRepository,
                servicePriceRepository,
                invoiceRepository,
                invoiceItemRepository,
                auditLogRepository,
                codeSequenceService
        );
    }

    @Test
    void checkAllergySafety_detectsPenicillinCrossReactivityWithAmoxicillin() {
        Patient patient = new Patient();
        patient.setId("pat-1");
        patient.setAllergies("Dị ứng Penicillin");

        Medicine amox = new Medicine();
        amox.setId("med-amox");
        amox.setName("Amoxicillin Domesco 500mg");
        amox.setGenericName("Amoxicillin trihydrat");

        when(patientRepository.findByIdAndDeletedAtIsNull("pat-1")).thenReturn(Optional.of(patient));
        when(medicineRepository.findById("med-amox")).thenReturn(Optional.of(amox));

        AllergyAlertDto result = prescriptionService.checkAllergySafety("pat-1", List.of("med-amox"));

        assertThat(result.hasAllergyRisk()).isTrue();
        assertThat(result.matchedAllergens()).hasSize(1);
        assertThat(result.matchedAllergens().get(0)).contains("Amoxicillin Domesco 500mg");
    }

    @Test
    void checkAllergySafety_detectsDirectAllergenInVietnamesePhrase() {
        Patient patient = new Patient();
        patient.setId("pat-2");
        patient.setAllergies("Dị ứng Aspirin, Hải sản");

        Medicine aspirin = new Medicine();
        aspirin.setId("med-asp");
        aspirin.setName("Aspirin pH8 81mg");
        aspirin.setGenericName("Acid acetylsalicylic");

        when(patientRepository.findByIdAndDeletedAtIsNull("pat-2")).thenReturn(Optional.of(patient));
        when(medicineRepository.findById("med-asp")).thenReturn(Optional.of(aspirin));

        AllergyAlertDto result = prescriptionService.checkAllergySafety("pat-2", List.of("med-asp"));

        assertThat(result.hasAllergyRisk()).isTrue();
        assertThat(result.matchedAllergens()).hasSize(1);
    }

    @Test
    void checkAllergySafety_returnsSafeForUnrelatedMedicineOrNoAllergies() {
        Patient patient = new Patient();
        patient.setId("pat-3");
        patient.setAllergies("Dị ứng Penicillin");

        Medicine paracetamol = new Medicine();
        paracetamol.setId("med-para");
        paracetamol.setName("Panadol Extra 500mg");
        paracetamol.setGenericName("Paracetamol + Caffeine");

        when(patientRepository.findByIdAndDeletedAtIsNull("pat-3")).thenReturn(Optional.of(patient));
        when(medicineRepository.findById("med-para")).thenReturn(Optional.of(paracetamol));

        AllergyAlertDto result = prescriptionService.checkAllergySafety("pat-3", List.of("med-para"));

        assertThat(result.hasAllergyRisk()).isFalse();
        assertThat(result.matchedAllergens()).isEmpty();
    }

    @Test
    void createOrUpdatePrescription_blocksOtherDoctorFromEditingEncounter() {
        Encounter encounter = new Encounter();
        encounter.setId("enc-1");
        encounter.setDoctorId("staff-doc-1");
        encounter.setPatientId("pat-1");
        encounter.setStatus("IN_PROGRESS");

        StaffProfile otherDoctor = new StaffProfile();
        otherDoctor.setId("staff-doc-2");
        otherDoctor.setUserId("user-doc-2");

        when(encounterRepository.findByIdAndDeletedAtIsNull("enc-1")).thenReturn(Optional.of(encounter));
        when(staffProfileRepository.findByUserId("user-doc-2")).thenReturn(Optional.of(otherDoctor));

        CreatePrescriptionRequest req = new CreatePrescriptionRequest(
                "enc-1",
                "J20 - Viêm phế quản cấp",
                "Uống nhiều nước",
                List.of(new PrescriptionItemRequest("med-1", 10, "1", "0", "1", "0", "Sau ăn", "UONG", 5, null))
        );

        assertThatThrownBy(() -> prescriptionService.createOrUpdatePrescription(req, "user-doc-2", "bs_huong"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.DATA_OWNERSHIP_VIOLATION);
    }

    @Test
    void updateServiceOrderResult_setsPerformedByFromCurrentUserIdAndChecksOwnership() {
        Encounter encounter = new Encounter();
        encounter.setId("enc-1");
        encounter.setDoctorId("staff-doc-1");
        encounter.setPatientId("pat-1");
        encounter.setStatus("IN_PROGRESS");

        StaffProfile assignedDoctor = new StaffProfile();
        assignedDoctor.setId("staff-doc-1");
        assignedDoctor.setUserId("user-doc-1");
        assignedDoctor.setFullName("BS. Nguyễn Văn Minh");

        ServiceOrder order = new ServiceOrder();
        order.setId("ord-1");
        order.setOrderCode("CD-20261214-001");
        order.setEncounterId("enc-1");
        order.setPatientId("pat-1");
        order.setDoctorId("staff-doc-1");
        order.setServiceId("svc-1");
        order.setServiceName("Tổng phân tích tế bào máu");
        order.setPrice(BigDecimal.valueOf(120000));
        order.setStatus("PENDING");

        when(serviceOrderRepository.findById("ord-1")).thenReturn(Optional.of(order));
        when(encounterRepository.findByIdAndDeletedAtIsNull("enc-1")).thenReturn(Optional.of(encounter));
        when(staffProfileRepository.findByUserId("user-doc-1")).thenReturn(Optional.of(assignedDoctor));
        when(serviceOrderRepository.save(any(ServiceOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(patientRepository.findByIdAndDeletedAtIsNull("pat-1")).thenReturn(Optional.empty());
        when(staffProfileRepository.findById("staff-doc-1")).thenReturn(Optional.of(assignedDoctor));

        ServiceOrderDto dto = serviceOrderService.updateServiceOrderResult(
                "ord-1",
                new UpdateServiceOrderResultRequest("WBC 7.5, RBC 4.8", "Chỉ số trong giới hạn bình thường", "COMPLETED"),
                "user-doc-1",
                "bs_minh"
        );

        assertThat(dto.status()).isEqualTo("COMPLETED");
        assertThat(dto.performedBy()).isEqualTo("staff-doc-1");
        assertThat(dto.conclusion()).isEqualTo("Chỉ số trong giới hạn bình thường");
        verify(auditLogRepository).save(any());
    }

    @Test
    void createServiceOrder_notifiesBillingToSyncInvoiceOfThisEncounter() {
        org.springframework.context.ApplicationEventPublisher publisher =
                org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class);
        serviceOrderService.setEventPublisher(publisher);

        Encounter encounter = new Encounter();
        encounter.setId("enc-1");
        encounter.setEncounterCode("PK-001");
        encounter.setDoctorId("staff-doc-1");
        encounter.setPatientId("pat-1");
        encounter.setStatus("IN_PROGRESS");

        StaffProfile doctor = new StaffProfile();
        doctor.setId("staff-doc-1");
        doctor.setUserId("user-doc-1");
        doctor.setFullName("BS. Minh");

        Patient patient = new Patient();
        patient.setId("pat-1");
        patient.setFullName("Trần Quốc An");
        patient.setPatientCode("BN-2026-0001");

        ServiceItem service = new ServiceItem();
        service.setId("svc-1");
        service.setCode("XN-MAU");
        service.setName("Xét nghiệm máu");

        ServicePrice price = new ServicePrice();
        price.setPrice(BigDecimal.valueOf(150000));

        Invoice existingInvoice = new Invoice();
        existingInvoice.setId("inv-1");
        existingInvoice.setStatus("UNPAID");
        existingInvoice.setTotalAmount(BigDecimal.valueOf(200000));
        existingInvoice.setPaidAmount(BigDecimal.ZERO);

        when(encounterRepository.findByIdAndDeletedAtIsNull("enc-1")).thenReturn(Optional.of(encounter));
        when(staffProfileRepository.findByUserId("user-doc-1")).thenReturn(Optional.of(doctor));
        when(patientRepository.findByIdAndDeletedAtIsNull("pat-1")).thenReturn(Optional.of(patient));
        when(serviceItemRepository.findById("svc-1")).thenReturn(Optional.of(service));
        when(servicePriceRepository.findFirstByServiceIdAndActiveTrueOrderByEffectiveFromDesc("svc-1")).thenReturn(Optional.of(price));
        when(serviceOrderRepository.save(any(ServiceOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        ServiceOrderDto dto = serviceOrderService.createServiceOrder(
                new CreateServiceOrderRequest("enc-1", "svc-1", "URGENT", "Nhịn ăn sáng"),
                "user-doc-1",
                "bs_minh"
        );

        assertThat(dto.priority()).isEqualTo("URGENT");
        assertThat(dto.price()).isEqualByComparingTo("150000");
        // Không còn gắn tiền vào hóa đơn bất kỳ của bệnh nhân (có thể là của lần khám khác):
        // module viện phí nhận sự kiện và đồng bộ hóa đơn của đúng lượt khám enc-1
        assertThat(existingInvoice.getTotalAmount()).isEqualByComparingTo("200000");
        verify(publisher).publishEvent(new com.clinicmanagement.clinical.event.EncounterBillingChangedEvent("enc-1"));
        org.mockito.Mockito.verifyNoInteractions(invoiceItemRepository);
    }
}

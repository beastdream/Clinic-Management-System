package com.clinicmanagement.billing.service;

import com.clinicmanagement.appointment.entity.Appointment;
import com.clinicmanagement.appointment.repository.AppointmentRepository;
import com.clinicmanagement.audit.repository.AuditLogRepository;
import com.clinicmanagement.audit.service.AuditTrailService;
import com.clinicmanagement.billing.dto.CreateInvoiceItemRequest;
import com.clinicmanagement.billing.dto.CreateInvoiceRequest;
import com.clinicmanagement.billing.dto.InvoiceResponse;
import com.clinicmanagement.billing.dto.PayInvoiceRequest;
import com.clinicmanagement.billing.entity.Invoice;
import com.clinicmanagement.billing.entity.InvoiceItem;
import com.clinicmanagement.billing.entity.Payment;
import com.clinicmanagement.billing.event.InvoicePaidEvent;
import com.clinicmanagement.billing.repository.InvoiceItemRepository;
import com.clinicmanagement.billing.repository.InvoiceRepository;
import com.clinicmanagement.billing.repository.PaymentRepository;
import com.clinicmanagement.clinic.entity.ServiceItem;
import com.clinicmanagement.clinic.entity.ServicePrice;
import com.clinicmanagement.clinic.repository.ServiceItemRepository;
import com.clinicmanagement.clinic.repository.ServicePriceRepository;
import com.clinicmanagement.clinical.entity.Encounter;
import com.clinicmanagement.clinical.entity.ServiceOrder;
import com.clinicmanagement.clinical.repository.EncounterRepository;
import com.clinicmanagement.clinical.repository.ServiceOrderRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.common.sequence.CodeSequenceService;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.patient.repository.PatientRepository;
import com.clinicmanagement.patient.repository.PatientUserLinkRepository;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Kiểm thử nghiệp vụ Thu ngân: tính tiền hóa đơn từ lượt khám (BigDecimal), chống thanh toán trùng,
 * chặn thanh toán hóa đơn đã hủy, phân quyền dữ liệu hóa đơn của bệnh nhân.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InvoiceServiceTest {

    @Mock InvoiceRepository invoiceRepository;
    @Mock InvoiceItemRepository invoiceItemRepository;
    @Mock PaymentRepository paymentRepository;
    @Mock PatientRepository patientRepository;
    @Mock ServiceItemRepository serviceItemRepository;
    @Mock ServicePriceRepository servicePriceRepository;
    @Mock StaffProfileRepository staffProfileRepository;
    @Mock PatientUserLinkRepository patientUserLinkRepository;
    @Mock AuditLogRepository auditLogRepository;
    @Mock AppointmentRepository appointmentRepository;
    @Mock EncounterRepository encounterRepository;
    @Mock ServiceOrderRepository serviceOrderRepository;
    @Mock AuditTrailService auditTrailService;
    @Mock ApplicationEventPublisher eventPublisher;
    @Mock CodeSequenceService codeSequenceService;

    InvoiceService invoiceService;

    ServiceItem examNoi;
    ServiceItem xnMau;
    ServiceItem xnDuong;
    ServiceItem sieuAm;

    @BeforeEach
    void setUp() {
        // Bản đọc có khóa trả cùng dữ liệu với bản đọc thường mà từng test đã stub
        when(invoiceRepository.findActiveByEncounterIdForUpdate(anyString()))
                .thenAnswer(inv -> invoiceRepository.findActiveByEncounterId(inv.getArgument(0)));
        when(codeSequenceService.nextCode(anyString(), anyInt(), any()))
                .thenAnswer(inv -> inv.getArgument(0, String.class) + "001");
        invoiceService = new InvoiceService(invoiceRepository, invoiceItemRepository, paymentRepository,
                patientRepository, serviceItemRepository, servicePriceRepository, staffProfileRepository,
                patientUserLinkRepository, auditLogRepository, appointmentRepository, encounterRepository,
                serviceOrderRepository, auditTrailService, eventPublisher, codeSequenceService);

        examNoi = service("svc-kham-noi", "DV_KHAM_NOI", "Khám Nội", "EXAM", "spec-noi");
        xnMau = service("svc-xn-mau", "XN_CONG_THUC_MAU", "Công thức máu", "LAB", null);
        xnDuong = service("svc-xn-duong", "XN_SINH_HOA_GLUCOSE", "Glucose", "LAB", null);
        sieuAm = service("svc-sieu-am", "SA_BUNG", "Siêu âm bụng", "RADIOLOGY", null);
        when(serviceItemRepository.findByActiveTrue()).thenReturn(List.of(examNoi, xnMau, xnDuong, sieuAm));
        for (ServiceItem s : List.of(examNoi, xnMau, xnDuong, sieuAm)) {
            when(serviceItemRepository.findById(s.getId())).thenReturn(Optional.of(s));
        }
        when(servicePriceRepository.findFirstByServiceIdAndActiveTrueOrderByEffectiveFromDesc("svc-kham-noi"))
                .thenReturn(Optional.of(price("150000.00")));
        when(servicePriceRepository.findFirstByServiceIdAndActiveTrueOrderByEffectiveFromDesc("svc-xn-mau"))
                .thenReturn(Optional.of(price("120000.00")));

        Encounter enc = new Encounter();
        enc.setId("enc-1");
        enc.setEncounterCode("PK-001");
        enc.setPatientId("pat-1");
        enc.setAppointmentId("apt-1");
        enc.setStatus("COMPLETED");
        when(encounterRepository.findByIdAndDeletedAtIsNull("enc-1")).thenReturn(Optional.of(enc));

        Appointment apt = new Appointment();
        apt.setId("apt-1");
        apt.setSpecialtyId("spec-noi");
        when(appointmentRepository.findById("apt-1")).thenReturn(Optional.of(apt));

        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> {
            Invoice i = inv.getArgument(0);
            if (i.getId() == null) {
                i.setId("inv-new");
            }
            return i;
        });
        when(invoiceRepository.existsByInvoiceCode(anyString())).thenReturn(false);
    }

    private static ServiceItem service(String id, String code, String name, String type, String specialtyId) {
        ServiceItem s = new ServiceItem();
        s.setId(id);
        s.setCode(code);
        s.setName(name);
        s.setServiceType(type);
        s.setSpecialtyId(specialtyId);
        s.setActive(true);
        return s;
    }

    private static ServicePrice price(String value) {
        ServicePrice p = new ServicePrice();
        p.setPrice(new BigDecimal(value));
        p.setEffectiveFrom(Instant.parse("2026-01-01T00:00:00Z"));
        p.setActive(true);
        return p;
    }

    private static ServiceOrder order(String id, ServiceItem s, String price, String status) {
        ServiceOrder o = new ServiceOrder();
        o.setId(id);
        o.setOrderCode("CD-" + id);
        o.setEncounterId("enc-1");
        o.setServiceId(s.getId());
        o.setServiceName(s.getName());
        o.setPrice(new BigDecimal(price));
        o.setStatus(status);
        return o;
    }

    private static Invoice unpaidInvoice(String id, BigDecimal total) {
        Invoice inv = new Invoice();
        inv.setId(id);
        inv.setInvoiceCode("HD-20261216-0001");
        inv.setPatientId("pat-1");
        inv.setEncounterId("enc-1");
        inv.setStatus("UNPAID");
        inv.setTotalAmount(total);
        inv.setPaidAmount(BigDecimal.ZERO);
        return inv;
    }

    // ------------------------------------------------------------------ lập hóa đơn từ lượt khám

    @Test
    void createFromEncounter_billsExamFeePlusActiveOrders_withExactBigDecimalTotal() {
        when(invoiceRepository.findActiveByEncounterId("enc-1")).thenReturn(List.of());
        // Danh sách chỉ định trả về mới nhất trước (giống repository thật)
        when(serviceOrderRepository.findByEncounterIdOrderByCreatedAtDesc("enc-1")).thenReturn(List.of(
                order("o3", sieuAm, "250000.00", "CANCELLED"),
                order("o2", xnDuong, "60000.50", "PENDING"),
                order("o1", xnMau, "120000.00", "PENDING")));

        InvoiceResponse res = invoiceService.createInvoiceFromEncounter("enc-1", "user-cashier");

        ArgumentCaptor<Invoice> captor = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepository).save(captor.capture());
        Invoice saved = captor.getValue();
        // 150.000 (phí khám) + 120.000 + 60.000,50 = 330.000,50 ; siêu âm đã hủy không tính
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("330000.50");
        assertThat(saved.getItems()).extracting(InvoiceItem::getSourceType)
                .containsExactly("EXAM_FEE", "SERVICE_ORDER", "SERVICE_ORDER");
        assertThat(saved.getItems()).extracting(InvoiceItem::getServiceOrderId)
                .containsExactly(null, "o1", "o2");
        assertThat(saved.getEncounterId()).isEqualTo("enc-1");
        assertThat(saved.getStatus()).isEqualTo("UNPAID");
        assertThat(res).isNotNull();
        verify(invoiceRepository).lockEncounterForBilling("enc-1");
    }

    @Test
    void sync_removesCancelledOrder_andAddsNewOrder_toExistingUnpaidInvoice() {
        Invoice unpaid = unpaidInvoice("inv-1", new BigDecimal("390000.00"));
        InvoiceItem fee = new InvoiceItem();
        fee.setServiceId("svc-kham-noi");
        fee.setTotalPrice(new BigDecimal("150000.00"));
        fee.setSourceType("EXAM_FEE");
        unpaid.addItem(fee);
        InvoiceItem cancelledLine = new InvoiceItem();
        cancelledLine.setServiceId("svc-sieu-am");
        cancelledLine.setTotalPrice(new BigDecimal("240000.00"));
        cancelledLine.setSourceType("SERVICE_ORDER");
        cancelledLine.setServiceOrderId("o3");
        unpaid.addItem(cancelledLine);

        when(invoiceRepository.findActiveByEncounterId("enc-1")).thenReturn(List.of(unpaid));
        when(serviceOrderRepository.findByEncounterIdOrderByCreatedAtDesc("enc-1")).thenReturn(List.of(
                order("o4", xnMau, "120000.00", "PENDING"),
                order("o3", sieuAm, "240000.00", "CANCELLED")));

        Invoice result = invoiceService.syncEncounterInvoice("enc-1", "user-doc");

        assertThat(result).isSameAs(unpaid);
        assertThat(unpaid.getItems()).extracting(InvoiceItem::getServiceOrderId).containsExactly(null, "o4");
        assertThat(unpaid.getTotalAmount()).isEqualByComparingTo("270000.00");
    }

    @Test
    void createFromEncounter_whenEverythingAlreadyPaid_isRejected() {
        Invoice paid = unpaidInvoice("inv-1", new BigDecimal("150000.00"));
        paid.setStatus("PAID");
        InvoiceItem fee = new InvoiceItem();
        fee.setServiceId("svc-kham-noi");
        fee.setTotalPrice(new BigDecimal("150000.00"));
        fee.setSourceType("EXAM_FEE");
        paid.addItem(fee);
        when(invoiceRepository.findActiveByEncounterId("enc-1")).thenReturn(List.of(paid));
        when(serviceOrderRepository.findByEncounterIdOrderByCreatedAtDesc("enc-1")).thenReturn(List.of());

        assertThatThrownBy(() -> invoiceService.createInvoiceFromEncounter("enc-1", "user-cashier"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVOICE_ALREADY_EXISTS_FOR_ENCOUNTER);
        verify(invoiceRepository, never()).save(any());
    }

    @Test
    void createFromEncounter_afterPaidInvoice_billsOnlyNewOrdersInSupplementaryInvoice() {
        Invoice paid = unpaidInvoice("inv-1", new BigDecimal("270000.00"));
        paid.setStatus("PAID");
        InvoiceItem fee = new InvoiceItem();
        fee.setServiceId("svc-kham-noi");
        fee.setTotalPrice(new BigDecimal("150000.00"));
        fee.setSourceType("EXAM_FEE");
        paid.addItem(fee);
        InvoiceItem paidOrder = new InvoiceItem();
        paidOrder.setServiceId("svc-xn-mau");
        paidOrder.setTotalPrice(new BigDecimal("120000.00"));
        paidOrder.setSourceType("SERVICE_ORDER");
        paidOrder.setServiceOrderId("o1");
        paid.addItem(paidOrder);
        when(invoiceRepository.findActiveByEncounterId("enc-1")).thenReturn(List.of(paid));
        when(serviceOrderRepository.findByEncounterIdOrderByCreatedAtDesc("enc-1")).thenReturn(List.of(
                order("o2", xnDuong, "60000.00", "PENDING"),
                order("o1", xnMau, "120000.00", "PAID")));

        invoiceService.createInvoiceFromEncounter("enc-1", "user-cashier");

        ArgumentCaptor<Invoice> captor = ArgumentCaptor.forClass(Invoice.class);
        verify(invoiceRepository).save(captor.capture());
        Invoice supplementary = captor.getValue();
        assertThat(supplementary).isNotSameAs(paid);
        assertThat(supplementary.getItems()).extracting(InvoiceItem::getServiceOrderId).containsExactly("o2");
        assertThat(supplementary.getTotalAmount()).isEqualByComparingTo("60000.00");
    }

    @Test
    void manualInvoice_forEncounterThatAlreadyHasInvoice_isRejected() {
        Patient patient = new Patient();
        patient.setId("pat-1");
        when(patientRepository.findByIdAndDeletedAtIsNull("pat-1")).thenReturn(Optional.of(patient));
        when(invoiceRepository.findActiveByEncounterId("enc-1")).thenReturn(List.of(unpaidInvoice("inv-1", BigDecimal.TEN)));

        CreateInvoiceRequest req = new CreateInvoiceRequest();
        req.setPatientId("pat-1");
        req.setEncounterId("enc-1");
        CreateInvoiceItemRequest item = new CreateInvoiceItemRequest();
        item.setServiceId("svc-xn-mau");
        item.setQuantity(1);
        req.setItems(List.of(item));

        assertThatThrownBy(() -> invoiceService.createInvoice(req, "user-cashier"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVOICE_ALREADY_EXISTS_FOR_ENCOUNTER);
    }

    // ------------------------------------------------------------------ thanh toán

    @Test
    void pay_marksPaid_recordsPayment_andNotifiesClinicalModule() {
        Invoice invoice = unpaidInvoice("inv-1", new BigDecimal("270000.00"));
        InvoiceItem orderLine = new InvoiceItem();
        orderLine.setServiceId("svc-xn-mau");
        orderLine.setTotalPrice(new BigDecimal("120000.00"));
        orderLine.setServiceOrderId("o1");
        invoice.addItem(orderLine);
        when(invoiceRepository.findByIdForUpdate("inv-1")).thenReturn(Optional.of(invoice));

        PayInvoiceRequest req = new PayInvoiceRequest();
        req.setPaymentMethod("CASH");
        invoiceService.payInvoice("inv-1", req, "user-cashier");

        assertThat(invoice.getStatus()).isEqualTo("PAID");
        assertThat(invoice.getPaidAmount()).isEqualByComparingTo("270000.00");
        ArgumentCaptor<Payment> payment = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(payment.capture());
        assertThat(payment.getValue().getAmount()).isEqualByComparingTo("270000.00");
        assertThat(payment.getValue().getStatus()).isEqualTo("SUCCESS");

        ArgumentCaptor<InvoicePaidEvent> event = ArgumentCaptor.forClass(InvoicePaidEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue().serviceOrderIds()).containsExactly("o1");
        verify(auditTrailService).record(eq("PAY_INVOICE"), eq("invoices"), eq("inv-1"), any(), any());
        // Bắt buộc dùng truy vấn có khóa bi quan
        verify(invoiceRepository, never()).findByIdAndDeletedAtIsNull(anyString());
    }

    @Test
    void pay_twice_isRejected_andNoSecondPaymentRecorded() {
        Invoice invoice = unpaidInvoice("inv-1", new BigDecimal("150000.00"));
        invoice.setStatus("PAID");
        when(invoiceRepository.findByIdForUpdate("inv-1")).thenReturn(Optional.of(invoice));

        PayInvoiceRequest req = new PayInvoiceRequest();
        req.setPaymentMethod("BANK_TRANSFER");
        assertThatThrownBy(() -> invoiceService.payInvoice("inv-1", req, "user-cashier"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVOICE_ALREADY_PAID);
        verify(paymentRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void pay_cancelledInvoice_isRejected() {
        Invoice invoice = unpaidInvoice("inv-1", new BigDecimal("150000.00"));
        invoice.setStatus("CANCELLED");
        when(invoiceRepository.findByIdForUpdate("inv-1")).thenReturn(Optional.of(invoice));

        PayInvoiceRequest req = new PayInvoiceRequest();
        req.setPaymentMethod("CASH");
        assertThatThrownBy(() -> invoiceService.payInvoice("inv-1", req, "user-cashier"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVOICE_ALREADY_CANCELLED);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void pay_emptyInvoice_isRejected() {
        Invoice invoice = unpaidInvoice("inv-1", BigDecimal.ZERO);
        when(invoiceRepository.findByIdForUpdate("inv-1")).thenReturn(Optional.of(invoice));

        PayInvoiceRequest req = new PayInvoiceRequest();
        req.setPaymentMethod("CASH");
        assertThatThrownBy(() -> invoiceService.payInvoice("inv-1", req, "user-cashier"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_PAYMENT_AMOUNT);
    }

    @Test
    void cancel_paidInvoice_isRejected() {
        Invoice invoice = unpaidInvoice("inv-1", new BigDecimal("150000.00"));
        invoice.setStatus("PAID");
        when(invoiceRepository.findByIdForUpdate("inv-1")).thenReturn(Optional.of(invoice));

        var req = new com.clinicmanagement.billing.dto.CancelInvoiceRequest();
        req.setCancellationReason("Nhập sai");
        assertThatThrownBy(() -> invoiceService.cancelInvoice("inv-1", req, "user-cashier"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVOICE_CANNOT_BE_CANCELLED);
    }

    // ------------------------------------------------------------------ trạng thái cho Dược sĩ & phân quyền

    @Test
    void paymentStatus_isFullyPaidOnlyWhenNoUnpaidInvoiceRemains() {
        Invoice paid = unpaidInvoice("inv-1", new BigDecimal("150000.00"));
        paid.setStatus("PAID");
        Invoice unpaid = unpaidInvoice("inv-2", new BigDecimal("60000.00"));
        when(invoiceRepository.findActiveByEncounterId("enc-1")).thenReturn(List.of(paid, unpaid));

        var status = invoiceService.getEncounterPaymentStatus("enc-1");
        assertThat(status.fullyPaid()).isFalse();
        assertThat(status.unpaidAmount()).isEqualByComparingTo("60000.00");

        when(invoiceRepository.findActiveByEncounterId("enc-1")).thenReturn(List.of(paid));
        assertThat(invoiceService.getEncounterPaymentStatus("enc-1").fullyPaid()).isTrue();

        when(invoiceRepository.findActiveByEncounterId("enc-1")).thenReturn(new ArrayList<>());
        assertThat(invoiceService.getEncounterPaymentStatus("enc-1").fullyPaid()).isFalse();
    }

    @Test
    void patientWithoutLinkedRecord_seesNoInvoices() {
        when(patientUserLinkRepository.findByUserId("user-patient")).thenReturn(Optional.empty());

        PageResponse<InvoiceResponse> page = invoiceService.searchInvoices(null, null, null, null, null,
                PageRequest.of(0, 10), "user-patient", Set.of("ROLE_PATIENT"));

        assertThat(page.getTotalElements()).isZero();
        verify(invoiceRepository, never()).searchInvoices(any(), any(), any(), any(), any(), any());
    }
}

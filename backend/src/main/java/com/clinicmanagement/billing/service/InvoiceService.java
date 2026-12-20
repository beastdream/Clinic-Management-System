package com.clinicmanagement.billing.service;

import com.clinicmanagement.appointment.repository.AppointmentRepository;
import com.clinicmanagement.audit.repository.AuditLogRepository;
import com.clinicmanagement.audit.service.AuditTrailService;
import com.clinicmanagement.billing.dto.*;
import com.clinicmanagement.billing.dto.EncounterBillingDtos.BillableEncounterResponse;
import com.clinicmanagement.billing.dto.EncounterBillingDtos.EncounterPaymentStatusResponse;
import com.clinicmanagement.billing.dto.EncounterBillingDtos.InvoiceBrief;
import com.clinicmanagement.billing.event.InvoicePaidEvent;
import com.clinicmanagement.clinical.entity.Encounter;
import com.clinicmanagement.clinical.entity.ServiceOrder;
import com.clinicmanagement.clinical.event.EncounterBillingChangedEvent;
import com.clinicmanagement.clinical.repository.ServiceOrderRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import com.clinicmanagement.billing.entity.Invoice;
import com.clinicmanagement.billing.entity.InvoiceItem;
import com.clinicmanagement.billing.entity.Payment;
import com.clinicmanagement.billing.repository.InvoiceItemRepository;
import com.clinicmanagement.billing.repository.InvoiceRepository;
import com.clinicmanagement.billing.repository.PaymentRepository;
import com.clinicmanagement.clinic.entity.ServiceItem;
import com.clinicmanagement.clinic.entity.ServicePrice;
import com.clinicmanagement.clinic.repository.ServiceItemRepository;
import com.clinicmanagement.clinic.repository.ServicePriceRepository;
import com.clinicmanagement.clinical.repository.EncounterRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.common.sequence.CodeSequenceService;
import com.clinicmanagement.notification.service.UserNotificationService;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.patient.entity.PatientUserLink;
import com.clinicmanagement.patient.repository.PatientRepository;
import com.clinicmanagement.patient.repository.PatientUserLinkRepository;
import com.clinicmanagement.security.SecurityContextHelper;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final PaymentRepository paymentRepository;
    private final PatientRepository patientRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final ServicePriceRepository servicePriceRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final PatientUserLinkRepository patientUserLinkRepository;
    private final AuditLogRepository auditLogRepository;
    private final AppointmentRepository appointmentRepository;
    private final EncounterRepository encounterRepository;
    private final ServiceOrderRepository serviceOrderRepository;
    private final AuditTrailService auditTrailService;
    private final ApplicationEventPublisher eventPublisher;
    private final CodeSequenceService codeSequenceService;
    private UserNotificationService userNotificationService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setUserNotificationService(UserNotificationService userNotificationService) {
        this.userNotificationService = userNotificationService;
    }

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            PaymentRepository paymentRepository,
            PatientRepository patientRepository,
            ServiceItemRepository serviceItemRepository,
            ServicePriceRepository servicePriceRepository,
            StaffProfileRepository staffProfileRepository,
            PatientUserLinkRepository patientUserLinkRepository,
            AuditLogRepository auditLogRepository,
            AppointmentRepository appointmentRepository,
            EncounterRepository encounterRepository,
            ServiceOrderRepository serviceOrderRepository,
            AuditTrailService auditTrailService,
            ApplicationEventPublisher eventPublisher,
            CodeSequenceService codeSequenceService
    ) {
        this.serviceOrderRepository = serviceOrderRepository;
        this.auditTrailService = auditTrailService;
        this.eventPublisher = eventPublisher;
        this.codeSequenceService = codeSequenceService;
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.paymentRepository = paymentRepository;
        this.patientRepository = patientRepository;
        this.serviceItemRepository = serviceItemRepository;
        this.servicePriceRepository = servicePriceRepository;
        this.staffProfileRepository = staffProfileRepository;
        this.patientUserLinkRepository = patientUserLinkRepository;
        this.auditLogRepository = auditLogRepository;
        this.appointmentRepository = appointmentRepository;
        this.encounterRepository = encounterRepository;
    }

    /**
     * Lấy danh sách dịch vụ y tế kèm đơn giá hiện hành để lập hóa đơn
     */
    public List<Map<String, Object>> getAvailableServicesWithPrices() {
        List<ServiceItem> services = serviceItemRepository.findByActiveTrue();
        List<Map<String, Object>> result = new ArrayList<>();

        for (ServiceItem s : services) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", s.getId());
            map.put("code", s.getCode());
            map.put("name", s.getName());
            map.put("serviceType", s.getServiceType());
            map.put("description", s.getDescription());

            Optional<ServicePrice> priceOpt = servicePriceRepository
                    .findFirstByServiceIdAndActiveTrueOrderByEffectiveFromDesc(s.getId());
            BigDecimal currentPrice = priceOpt.map(ServicePrice::getPrice).orElse(BigDecimal.ZERO);
            map.put("price", currentPrice);

            result.add(map);
        }

        return result;
    }

    /**
     * Tạo mới hóa đơn viện phí
     * Tổng tiền được tính toán trực tiếp từ cơ sở dữ liệu (Server-side calculation)
     */
    @Transactional
    public InvoiceResponse createInvoice(CreateInvoiceRequest request, String currentUserId) {
        Patient patient = patientRepository.findByIdAndDeletedAtIsNull(request.getPatientId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PATIENT_NOT_FOUND));

        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Hóa đơn phải có ít nhất một dịch vụ");
        }

        String encounterId = request.getEncounterId() != null && !request.getEncounterId().isBlank() ? request.getEncounterId() : null;
        if (encounterId != null) {
            // Lượt khám đã có hóa đơn thì phải dùng chức năng "Lập hóa đơn từ lượt khám" để tránh tính tiền trùng
            invoiceRepository.lockEncounterForBilling(encounterId);
            if (!invoiceRepository.findActiveByEncounterIdForUpdate(encounterId).isEmpty()) {
                throw new BusinessException(ErrorCode.INVOICE_ALREADY_EXISTS_FOR_ENCOUNTER);
            }
        }

        Invoice invoice = new Invoice();
        invoice.setInvoiceCode(generateInvoiceCode());
        invoice.setPatientId(patient.getId());
        invoice.setEncounterId(request.getEncounterId() != null && !request.getEncounterId().isBlank() ? request.getEncounterId() : null);
        invoice.setAppointmentId(request.getAppointmentId() != null && !request.getAppointmentId().isBlank() ? request.getAppointmentId() : null);
        invoice.setStatus("UNPAID");
        invoice.setNotes(request.getNotes());
        invoice.setCreatedBy(currentUserId);

        BigDecimal calculatedTotal = BigDecimal.ZERO;

        for (CreateInvoiceItemRequest itemReq : request.getItems()) {
            ServiceItem service = serviceItemRepository.findById(itemReq.getServiceId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy dịch vụ y tế mã: " + itemReq.getServiceId()));

            Optional<ServicePrice> priceOpt = servicePriceRepository
                    .findFirstByServiceIdAndActiveTrueOrderByEffectiveFromDesc(service.getId());

            if (priceOpt.isEmpty()) {
                throw new BusinessException(ErrorCode.SERVICE_PRICE_NOT_FOUND, "Không tìm thấy giá cho dịch vụ: " + service.getName());
            }

            BigDecimal unitPrice = priceOpt.get().getPrice();
            int qty = Math.max(1, itemReq.getQuantity());
            BigDecimal itemTotal = unitPrice.multiply(BigDecimal.valueOf(qty));

            InvoiceItem item = new InvoiceItem();
            item.setServiceId(service.getId());
            item.setServiceCode(service.getCode());
            item.setServiceName(service.getName());
            item.setUnitPrice(unitPrice);
            item.setQuantity(qty);
            item.setTotalPrice(itemTotal);

            invoice.addItem(item);
            calculatedTotal = calculatedTotal.add(itemTotal);
        }

        invoice.setTotalAmount(calculatedTotal);
        invoice.setPaidAmount(BigDecimal.ZERO);

        Invoice saved = invoiceRepository.save(invoice);

        auditTrailService.record("CREATE_INVOICE", "invoices", saved.getId(), null, Map.of(
                "invoiceCode", saved.getInvoiceCode(),
                "patientCode", patient.getPatientCode(),
                "totalAmount", calculatedTotal,
                "itemCount", saved.getItems().size(),
                "source", "MANUAL"));

        return mapToResponse(saved);
    }

    /**
     * Ghi nhận thanh toán hóa đơn (CASH / BANK_TRANSFER)
     * Đảm bảo tính toàn vẹn giao dịch (ACID) & Chống thanh toán trùng (Idempotent)
     */
    @Transactional
    public InvoiceResponse payInvoice(String id, PayInvoiceRequest request, String currentUserId) {
        // Khóa bi quan: giao dịch thứ hai bấm "Thu tiền" cùng lúc phải chờ, rồi thấy trạng thái PAID và bị từ chối
        Invoice invoice = invoiceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVOICE_NOT_FOUND));

        if ("PAID".equalsIgnoreCase(invoice.getStatus())) {
            throw new BusinessException(ErrorCode.INVOICE_ALREADY_PAID);
        }

        if ("CANCELLED".equalsIgnoreCase(invoice.getStatus())) {
            throw new BusinessException(ErrorCode.INVOICE_ALREADY_CANCELLED);
        }

        if (invoice.getTotalAmount() == null || invoice.getTotalAmount().signum() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_PAYMENT_AMOUNT, "Hóa đơn chưa có dịch vụ nào, không thể thu tiền");
        }

        Optional<StaffProfile> cashierProfileOpt = staffProfileRepository.findByUserId(currentUserId);
        String cashierId = cashierProfileOpt.map(StaffProfile::getId).orElse(null);

        // 1. Cập nhật trạng thái hóa đơn
        invoice.setStatus("PAID");
        invoice.setPaidAmount(invoice.getTotalAmount());
        invoice.setPaymentMethod(request.getPaymentMethod());
        invoice.setPaidAt(LocalDateTime.now());
        invoice.setCashierId(cashierId);
        if (request.getNotes() != null && !request.getNotes().isBlank()) {
            invoice.setNotes(invoice.getNotes() != null ? invoice.getNotes() + "\n" + request.getNotes() : request.getNotes());
        }

        // 2. Tạo bản ghi thanh toán tài chính (Payments ledger)
        Payment payment = new Payment();
        payment.setPaymentCode(generatePaymentCode());
        payment.setInvoiceId(invoice.getId());
        payment.setAmount(invoice.getTotalAmount());
        payment.setPaymentMethod(request.getPaymentMethod());
        payment.setTransactionReference(request.getTransactionReference() != null && !request.getTransactionReference().isBlank() 
                ? request.getTransactionReference() 
                : ("CASH".equalsIgnoreCase(request.getPaymentMethod()) ? "TM-QUAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase() : null));
        payment.setCashierId(cashierId);
        payment.setStatus("SUCCESS");
        payment.setNotes(request.getNotes());

        paymentRepository.save(payment);
        Invoice saved = invoiceRepository.save(invoice);

        auditTrailService.record("PAY_INVOICE", "invoices", saved.getId(),
                Map.of("status", "UNPAID", "paidAmount", BigDecimal.ZERO),
                Map.of("status", "PAID",
                        "invoiceCode", saved.getInvoiceCode(),
                        "paidAmount", saved.getPaidAmount(),
                        "paymentMethod", saved.getPaymentMethod(),
                        "paymentCode", payment.getPaymentCode(),
                        "transactionReference", String.valueOf(payment.getTransactionReference())));

        List<String> orderIds = saved.getItems().stream()
                .map(InvoiceItem::getServiceOrderId)
                .filter(Objects::nonNull)
                .toList();
        eventPublisher.publishEvent(new InvoicePaidEvent(saved.getId(), saved.getEncounterId(), orderIds));

        if (userNotificationService != null) {
            String patName = patientRepository.findByIdAndDeletedAtIsNull(saved.getPatientId())
                    .map(Patient::getFullName)
                    .orElse("Bệnh nhân");
            if (saved.getEncounterId() != null) {
                userNotificationService.notifyRole(
                        "ROLE_PHARMACIST",
                        "INVOICE_PAID_FOR_DISPENSING",
                        UserNotificationService.SEVERITY_SUCCESS,
                        "Bệnh nhân đã thanh toán — sẵn sàng cấp phát thuốc",
                        "Hóa đơn " + saved.getInvoiceCode() + " của bệnh nhân " + patName
                                + " đã được Thu ngân xác nhận thanh toán.",
                        "/pharmacy/dispensing",
                        saved.getId()
                );
            }
            patientUserLinkRepository.findByPatientId(saved.getPatientId()).ifPresent(link ->
                    userNotificationService.notifyUser(
                            link.getUserId(),
                            "INVOICE_PAID",
                            UserNotificationService.SEVERITY_SUCCESS,
                            "Thanh toán hóa đơn thành công",
                            "Hóa đơn viện phí " + saved.getInvoiceCode() + " (" + saved.getTotalAmount().toPlainString()
                                    + " VNĐ) đã được xác nhận thanh toán.",
                            "/portal/invoices",
                            saved.getId()
                    ));
        }

        return mapToResponse(saved);
    }

    /**
     * Hủy hóa đơn viện phí
     * Chỉ được phép hủy khi hóa đơn ở trạng thái UNPAID
     */
    @Transactional
    public InvoiceResponse cancelInvoice(String id, CancelInvoiceRequest request, String currentUserId) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVOICE_NOT_FOUND));

        if ("PAID".equalsIgnoreCase(invoice.getStatus())) {
            throw new BusinessException(ErrorCode.INVOICE_CANNOT_BE_CANCELLED);
        }

        if ("CANCELLED".equalsIgnoreCase(invoice.getStatus())) {
            throw new BusinessException(ErrorCode.INVOICE_ALREADY_CANCELLED);
        }

        invoice.setStatus("CANCELLED");
        invoice.setCancellationReason(request.getCancellationReason());

        Invoice saved = invoiceRepository.save(invoice);

        auditTrailService.record("CANCEL_INVOICE", "invoices", saved.getId(),
                Map.of("status", "UNPAID"),
                Map.of("status", "CANCELLED",
                        "invoiceCode", saved.getInvoiceCode(),
                        "reason", String.valueOf(request.getCancellationReason())));

        return mapToResponse(saved);
    }

    /**
     * Xem chi tiết hóa đơn (kèm danh sách dịch vụ chi tiết và lịch sử thanh toán)
     */
    public InvoiceResponse getInvoiceById(String id, String currentUserId, Set<String> roles) {
        Invoice invoice = invoiceRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVOICE_NOT_FOUND));

        // Kiểm tra quyền sở hữu đối với Bệnh nhân
        if (roles.contains("ROLE_PATIENT")) {
            PatientUserLink link = patientUserLinkRepository.findByUserId(currentUserId).orElse(null);
            if (link == null || !invoice.getPatientId().equals(link.getPatientId())) {
                throw new BusinessException(ErrorCode.DATA_OWNERSHIP_VIOLATION, "Bệnh nhân chỉ được xem hóa đơn của chính mình");
            }
        }

        return mapToResponse(invoice);
    }

    /**
     * Tìm kiếm và phân trang danh sách hóa đơn theo ngày và trạng thái
     */
    public PageResponse<InvoiceResponse> searchInvoices(
            String patientId,
            String status,
            LocalDate fromDate,
            LocalDate toDate,
            String search,
            Pageable pageable,
            String currentUserId,
            Set<String> roles
    ) {
        if (roles.contains("ROLE_PATIENT")) {
            PatientUserLink link = patientUserLinkRepository.findByUserId(currentUserId).orElse(null);
            if (link == null) {
                // Tài khoản bệnh nhân chưa liên kết hồ sơ: không được thấy hóa đơn của ai cả
                return PageResponse.from(Page.empty(pageable));
            }
            patientId = link.getPatientId();
        }

        Instant fromInstant = fromDate != null ? fromDate.atStartOfDay(ZoneId.systemDefault()).toInstant() : null;
        Instant toInstant = toDate != null ? toDate.atTime(LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant() : null;

        String filterStatus = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) ? status.toUpperCase() : null;
        String filterSearch = (search != null && !search.isBlank()) ? search.trim() : null;

        Page<Invoice> page = invoiceRepository.searchInvoices(
                patientId,
                filterStatus,
                fromInstant,
                toInstant,
                filterSearch,
                pageable
        );

        return PageResponse.from(page.map(this::mapToResponse));
    }

    /**
     * Báo cáo tổng hợp doanh thu và số lượng hóa đơn
     */
    public BillingSummaryResponse getBillingSummary() {
        BigDecimal totalPaid = invoiceRepository.calculateTotalPaidRevenue();
        BigDecimal totalUnpaid = invoiceRepository.calculateTotalUnpaidAmount();
        long totalCount = invoiceRepository.countByDeletedAtIsNull();
        long paidCount = invoiceRepository.countByDeletedAtIsNullAndStatus("PAID");
        long unpaidCount = invoiceRepository.countByDeletedAtIsNullAndStatus("UNPAID");
        long cancelledCount = invoiceRepository.countByDeletedAtIsNullAndStatus("CANCELLED");

        return new BillingSummaryResponse(
                totalPaid,
                totalUnpaid,
                totalCount,
                paidCount,
                unpaidCount,
                cancelledCount
        );
    }

    private InvoiceResponse mapToResponse(Invoice invoice) {
        InvoiceResponse res = new InvoiceResponse();
        res.setId(invoice.getId());
        res.setInvoiceCode(invoice.getInvoiceCode());
        res.setPatientId(invoice.getPatientId());
        res.setEncounterId(invoice.getEncounterId());
        res.setAppointmentId(invoice.getAppointmentId());
        res.setTotalAmount(invoice.getTotalAmount());
        res.setPaidAmount(invoice.getPaidAmount());
        res.setStatus(invoice.getStatus());
        res.setPaymentMethod(invoice.getPaymentMethod());
        res.setPaidAt(invoice.getPaidAt());
        res.setCashierId(invoice.getCashierId());
        res.setNotes(invoice.getNotes());
        res.setCancellationReason(invoice.getCancellationReason());
        res.setCreatedBy(invoice.getCreatedBy());
        res.setCreatedAt(invoice.getCreatedAt());
        res.setUpdatedAt(invoice.getUpdatedAt());

        // Lấy thông tin Bệnh nhân
        patientRepository.findByIdAndDeletedAtIsNull(invoice.getPatientId()).ifPresent(p -> {
            res.setPatientCode(p.getPatientCode());
            res.setPatientName(p.getFullName());
            res.setPatientPhone(p.getPhone());
            res.setPatientGender(p.getGender());
            res.setPatientDateOfBirth(p.getDateOfBirth() != null ? p.getDateOfBirth().toString() : null);
            res.setPatientAddress(p.getAddress());
        });

        // Lấy thông tin Thu ngân
        if (invoice.getCashierId() != null) {
            staffProfileRepository.findById(invoice.getCashierId())
                    .ifPresent(cashier -> res.setCashierName(cashier.getFullName()));
        }

        // Lấy thông tin Lượt khám nếu có
        if (invoice.getEncounterId() != null) {
            encounterRepository.findById(invoice.getEncounterId())
                    .ifPresent(enc -> res.setEncounterCode(enc.getEncounterCode()));
        }

        // Lấy thông tin Lịch hẹn nếu có
        if (invoice.getAppointmentId() != null) {
            appointmentRepository.findById(invoice.getAppointmentId())
                    .ifPresent(apt -> res.setAppointmentCode(apt.getAppointmentCode()));
        }

        // Dòng chi tiết dịch vụ
        List<InvoiceItem> items = invoiceItemRepository.findByInvoiceId(invoice.getId());
        List<InvoiceItemResponse> itemResponses = items.stream().map(item -> {
            InvoiceItemResponse r = new InvoiceItemResponse();
            r.setId(item.getId());
            r.setServiceId(item.getServiceId());
            r.setServiceCode(item.getServiceCode());
            r.setServiceName(item.getServiceName());
            r.setUnitPrice(item.getUnitPrice());
            r.setQuantity(item.getQuantity());
            r.setTotalPrice(item.getTotalPrice());
            r.setSourceType(item.getSourceType());
            return r;
        }).toList();
        res.setItems(itemResponses);

        // Lịch sử thanh toán
        List<Payment> payments = paymentRepository.findByInvoiceIdOrderByCreatedAtDesc(invoice.getId());
        List<PaymentResponse> paymentResponses = payments.stream().map(pay -> {
            PaymentResponse pRes = new PaymentResponse();
            pRes.setId(pay.getId());
            pRes.setPaymentCode(pay.getPaymentCode());
            pRes.setAmount(pay.getAmount());
            pRes.setPaymentMethod(pay.getPaymentMethod());
            pRes.setTransactionReference(pay.getTransactionReference());
            pRes.setCashierId(pay.getCashierId());
            if (pay.getCashierId() != null) {
                staffProfileRepository.findById(pay.getCashierId())
                        .ifPresent(c -> pRes.setCashierName(c.getFullName()));
            }
            pRes.setStatus(pay.getStatus());
            pRes.setNotes(pay.getNotes());
            pRes.setCreatedAt(pay.getCreatedAt());
            return pRes;
        }).toList();
        res.setPayments(paymentResponses);

        return res;
    }

    // =====================================================================
    // LẬP HÓA ĐƠN TỪ LƯỢT KHÁM (phí khám + chỉ định cận lâm sàng phát sinh)
    // =====================================================================

    /**
     * Thu ngân bấm "Lập hóa đơn" cho một lượt khám: gom phí khám và mọi chỉ định CLS chưa tính tiền
     * vào hóa đơn chưa thanh toán của lượt khám (tạo mới nếu chưa có). Giá lấy từ máy chủ, cộng bằng BigDecimal.
     */
    @Transactional
    public InvoiceResponse createInvoiceFromEncounter(String encounterId, String currentUserId) {
        Invoice invoice = syncEncounterInvoice(encounterId, currentUserId);
        if (invoice == null) {
            boolean hasPaid = invoiceRepository.findActiveByEncounterId(encounterId).stream()
                    .anyMatch(i -> "PAID".equals(i.getStatus()));
            throw hasPaid
                    ? new BusinessException(ErrorCode.INVOICE_ALREADY_EXISTS_FOR_ENCOUNTER,
                            "Lượt khám đã được thanh toán đủ, không còn dịch vụ nào chưa thu tiền")
                    : new BusinessException(ErrorCode.NOTHING_TO_BILL);
        }
        return mapToResponse(invoice);
    }

    /** Khi bác sĩ thêm / hủy chỉ định: tự cập nhật hóa đơn chưa thanh toán của lượt khám. */
    @EventListener
    @Transactional
    public void onEncounterBillingChanged(EncounterBillingChangedEvent event) {
        syncEncounterInvoice(event.encounterId(), SecurityContextHelper.getCurrentUserId().orElse(null));
    }

    /**
     * Đồng bộ hóa đơn chưa thanh toán của lượt khám với dữ liệu lâm sàng.
     * Trả về hóa đơn UNPAID sau khi đồng bộ, hoặc null nếu không có gì phải thu.
     */
    Invoice syncEncounterInvoice(String encounterId, String currentUserId) {
        Encounter encounter = encounterRepository.findByIdAndDeletedAtIsNull(encounterId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ENCOUNTER_NOT_FOUND));
        if ("CANCELLED".equalsIgnoreCase(encounter.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Lượt khám đã hủy, không thể lập hóa đơn");
        }

        // Tuần tự hóa theo lượt khám: hai thu ngân (hoặc bác sĩ + thu ngân) thao tác cùng lúc không tạo hóa đơn trùng
        invoiceRepository.lockEncounterForBilling(encounterId);

        List<Invoice> activeInvoices = invoiceRepository.findActiveByEncounterIdForUpdate(encounterId);
        Invoice unpaid = activeInvoices.stream().filter(i -> "UNPAID".equals(i.getStatus())).findFirst().orElse(null);
        List<ServiceOrder> orders = serviceOrderRepository.findByEncounterIdOrderByCreatedAtDesc(encounterId);
        Set<String> cancelledOrderIds = new HashSet<>();
        orders.stream().filter(o -> "CANCELLED".equalsIgnoreCase(o.getStatus())).forEach(o -> cancelledOrderIds.add(o.getId()));

        // 1. Bỏ khỏi hóa đơn chưa thanh toán các chỉ định bác sĩ đã hủy
        boolean changed = false;
        if (unpaid != null) {
            changed = unpaid.getItems().removeIf(it -> it.getServiceOrderId() != null && cancelledOrderIds.contains(it.getServiceOrderId()));
        }

        // 2. Xác định những gì đã được tính tiền (theo mã chỉ định; dữ liệu cũ thì khớp theo dịch vụ)
        Set<String> billedOrderIds = new HashSet<>();
        List<InvoiceItem> legacyItems = new ArrayList<>();
        boolean examFeeBilled = false;
        Set<String> examServiceIds = examServiceIds();
        for (Invoice inv : activeInvoices) {
            for (InvoiceItem it : inv.getItems()) {
                if (it.getServiceOrderId() != null) {
                    billedOrderIds.add(it.getServiceOrderId());
                } else if ("EXAM_FEE".equals(it.getSourceType()) || examServiceIds.contains(it.getServiceId())) {
                    examFeeBilled = true;
                } else {
                    legacyItems.add(it);
                }
            }
        }

        // 3. Các dòng mới cần thêm
        List<InvoiceItem> newLines = new ArrayList<>();
        if (!examFeeBilled) {
            resolveExamFeeLine(encounter).ifPresent(newLines::add);
        }
        List<ServiceOrder> chronological = new ArrayList<>(orders);
        Collections.reverse(chronological);
        for (ServiceOrder order : chronological) {
            if (cancelledOrderIds.contains(order.getId()) || billedOrderIds.contains(order.getId())) {
                continue;
            }
            Optional<InvoiceItem> legacyMatch = legacyItems.stream()
                    .filter(it -> order.getServiceId().equals(it.getServiceId()))
                    .findFirst();
            if (legacyMatch.isPresent()) {
                // Hóa đơn cũ (trước V12) đã có dịch vụ này: gắn mã chỉ định thay vì tính tiền lần nữa
                InvoiceItem legacy = legacyMatch.get();
                legacyItems.remove(legacy);
                if ("UNPAID".equals(legacy.getInvoice().getStatus())) {
                    legacy.setSourceType("SERVICE_ORDER");
                    legacy.setServiceOrderId(order.getId());
                    changed = true;
                }
                continue;
            }
            newLines.add(serviceOrderLine(order));
        }

        if (newLines.isEmpty() && !changed) {
            return unpaid;
        }

        boolean created = false;
        if (unpaid == null) {
            if (newLines.isEmpty()) {
                return null;
            }
            unpaid = new Invoice();
            unpaid.setInvoiceCode(generateInvoiceCode());
            unpaid.setPatientId(encounter.getPatientId());
            unpaid.setEncounterId(encounter.getId());
            unpaid.setAppointmentId(encounter.getAppointmentId());
            unpaid.setStatus("UNPAID");
            unpaid.setPaidAmount(BigDecimal.ZERO);
            unpaid.setCreatedBy(currentUserId);
            unpaid.setNotes("Lập từ lượt khám " + encounter.getEncounterCode());
            created = true;
        }
        newLines.forEach(unpaid::addItem);
        BigDecimal total = unpaid.recalculateTotal();
        if (unpaid.getItems().isEmpty()) {
            // Mọi dịch vụ đều đã bị hủy: hủy hóa đơn rỗng (không xóa vật lý)
            unpaid.setStatus("CANCELLED");
            unpaid.setCancellationReason("Tất cả chỉ định của lượt khám đã bị hủy");
        }
        Invoice saved = invoiceRepository.save(unpaid);

        auditTrailService.record(created ? "CREATE_INVOICE" : "SYNC_INVOICE", "invoices", saved.getId(), null, Map.of(
                "invoiceCode", saved.getInvoiceCode(),
                "encounterCode", encounter.getEncounterCode(),
                "addedLines", newLines.size(),
                "totalAmount", total,
                "source", "ENCOUNTER"));
        return "CANCELLED".equals(saved.getStatus()) ? null : saved;
    }

    /** Lượt khám trong ngày kèm tình trạng lập hóa đơn, cho quầy thu ngân. */
    public List<BillableEncounterResponse> getBillableEncounters(LocalDate date) {
        List<Encounter> encounters = encounterRepository
                .findByEncounterDateTimeBetweenAndDeletedAtIsNullOrderByEncounterDateTimeDesc(
                        date.atStartOfDay(), date.plusDays(1).atStartOfDay())
                .stream()
                .filter(e -> !"CANCELLED".equalsIgnoreCase(e.getStatus()))
                .toList();
        if (encounters.isEmpty()) {
            return List.of();
        }

        Map<String, List<Invoice>> invoicesByEncounter = new HashMap<>();
        invoiceRepository.findByEncounterIdInAndDeletedAtIsNull(encounters.stream().map(Encounter::getId).toList())
                .forEach(inv -> invoicesByEncounter.computeIfAbsent(inv.getEncounterId(), k -> new ArrayList<>()).add(inv));

        return encounters.stream().map(enc -> {
            List<Invoice> invoices = invoicesByEncounter.getOrDefault(enc.getId(), List.of());
            List<Invoice> active = invoices.stream().filter(i -> !"CANCELLED".equals(i.getStatus())).toList();
            Set<String> billedOrderIds = new HashSet<>();
            Set<String> billedServiceIds = new HashSet<>();
            active.forEach(i -> i.getItems().forEach(it -> {
                if (it.getServiceOrderId() != null) {
                    billedOrderIds.add(it.getServiceOrderId());
                } else {
                    billedServiceIds.add(it.getServiceId());
                }
            }));
            int unbilled = (int) serviceOrderRepository.findByEncounterIdOrderByCreatedAtDesc(enc.getId()).stream()
                    .filter(o -> !"CANCELLED".equalsIgnoreCase(o.getStatus()))
                    .filter(o -> !billedOrderIds.contains(o.getId()) && !billedServiceIds.contains(o.getServiceId()))
                    .count();

            String state;
            if (active.isEmpty()) {
                state = "NOT_BILLED";
            } else if (unbilled > 0) {
                state = "NEEDS_UPDATE";
            } else if (active.stream().anyMatch(i -> "UNPAID".equals(i.getStatus()))) {
                state = "UNPAID";
            } else {
                state = "PAID";
            }

            Patient patient = patientRepository.findByIdAndDeletedAtIsNull(enc.getPatientId()).orElse(null);
            String doctorName = enc.getDoctorId() != null
                    ? staffProfileRepository.findById(enc.getDoctorId()).map(StaffProfile::getFullName).orElse(null) : null;

            return new BillableEncounterResponse(
                    enc.getId(),
                    enc.getEncounterCode(),
                    enc.getEncounterDateTime(),
                    enc.getStatus(),
                    enc.getPatientId(),
                    patient != null ? patient.getPatientCode() : null,
                    patient != null ? patient.getFullName() : null,
                    doctorName,
                    state,
                    unbilled,
                    invoices.stream().map(InvoiceService::brief).toList()
            );
        }).toList();
    }

    /** Lượt khám đã thanh toán đủ chưa (Dược sĩ kiểm tra trước khi cấp phát thuốc). */
    public EncounterPaymentStatusResponse getEncounterPaymentStatus(String encounterId) {
        encounterRepository.findByIdAndDeletedAtIsNull(encounterId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ENCOUNTER_NOT_FOUND));
        List<Invoice> active = invoiceRepository.findActiveByEncounterId(encounterId);
        List<Invoice> unpaid = active.stream().filter(i -> "UNPAID".equals(i.getStatus())).toList();
        BigDecimal unpaidAmount = unpaid.stream().map(Invoice::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new EncounterPaymentStatusResponse(
                encounterId,
                !active.isEmpty() && unpaid.isEmpty(),
                unpaid.size(),
                unpaidAmount,
                active.stream().map(InvoiceService::brief).toList()
        );
    }

    private static InvoiceBrief brief(Invoice i) {
        return new InvoiceBrief(i.getId(), i.getInvoiceCode(), i.getStatus(), i.getTotalAmount());
    }

    private Set<String> examServiceIds() {
        Set<String> ids = new HashSet<>();
        serviceItemRepository.findByActiveTrue().stream()
                .filter(s -> "EXAM".equalsIgnoreCase(s.getServiceType()))
                .forEach(s -> ids.add(s.getId()));
        return ids;
    }

    /** Phí khám theo chuyên khoa của lịch hẹn; không có thì dùng dịch vụ khám chung đầu tiên. */
    private Optional<InvoiceItem> resolveExamFeeLine(Encounter encounter) {
        String specialtyId = encounter.getAppointmentId() != null
                ? appointmentRepository.findById(encounter.getAppointmentId()).map(a -> a.getSpecialtyId()).orElse(null)
                : null;

        List<ServiceItem> examServices = serviceItemRepository.findByActiveTrue().stream()
                .filter(s -> "EXAM".equalsIgnoreCase(s.getServiceType()))
                .sorted(Comparator.comparing(ServiceItem::getCode))
                .toList();
        Optional<ServiceItem> service = examServices.stream()
                .filter(s -> specialtyId != null && specialtyId.equals(s.getSpecialtyId()))
                .findFirst()
                .or(() -> examServices.stream().findFirst());
        if (service.isEmpty()) {
            return Optional.empty();
        }

        ServiceItem s = service.get();
        BigDecimal price = servicePriceRepository.findFirstByServiceIdAndActiveTrueOrderByEffectiveFromDesc(s.getId())
                .map(ServicePrice::getPrice)
                .orElseThrow(() -> new BusinessException(ErrorCode.SERVICE_PRICE_NOT_FOUND,
                        "Chưa có bảng giá cho dịch vụ khám: " + s.getName()));

        InvoiceItem item = new InvoiceItem();
        item.setServiceId(s.getId());
        item.setServiceCode(s.getCode());
        item.setServiceName(s.getName());
        item.setUnitPrice(price);
        item.setQuantity(1);
        item.setTotalPrice(price);
        item.setSourceType("EXAM_FEE");
        return Optional.of(item);
    }

    /** Dòng hóa đơn cho một chỉ định CLS: dùng đơn giá đã chốt tại thời điểm bác sĩ chỉ định. */
    private InvoiceItem serviceOrderLine(ServiceOrder order) {
        ServiceItem service = serviceItemRepository.findById(order.getServiceId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy dịch vụ của chỉ định " + order.getOrderCode()));
        BigDecimal price = order.getPrice() != null ? order.getPrice() : BigDecimal.ZERO;

        InvoiceItem item = new InvoiceItem();
        item.setServiceId(service.getId());
        item.setServiceCode(service.getCode());
        item.setServiceName(order.getServiceName() != null ? order.getServiceName() : service.getName());
        item.setUnitPrice(price);
        item.setQuantity(1);
        item.setTotalPrice(price);
        item.setSourceType("SERVICE_ORDER");
        item.setServiceOrderId(order.getId());
        return item;
    }

    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private String generateInvoiceCode() {
        String prefix = "HD-" + LocalDate.now(CLINIC_ZONE).format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        return codeSequenceService.nextCode(prefix, 3, invoiceRepository::existsByInvoiceCode);
    }

    private String generatePaymentCode() {
        String datePrefix = LocalDate.now(CLINIC_ZONE).format(DateTimeFormatter.BASIC_ISO_DATE);
        return "TT-" + datePrefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}


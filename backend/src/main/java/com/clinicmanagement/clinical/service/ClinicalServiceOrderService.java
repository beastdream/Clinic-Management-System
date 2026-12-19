package com.clinicmanagement.clinical.service;

import com.clinicmanagement.audit.entity.AuditLog;
import com.clinicmanagement.audit.repository.AuditLogRepository;
import com.clinicmanagement.billing.event.InvoicePaidEvent;
import com.clinicmanagement.billing.repository.InvoiceItemRepository;
import com.clinicmanagement.clinical.event.EncounterBillingChangedEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import com.clinicmanagement.billing.repository.InvoiceRepository;
import com.clinicmanagement.clinic.entity.ServiceItem;
import com.clinicmanagement.clinic.entity.ServicePrice;
import com.clinicmanagement.clinic.repository.ServiceItemRepository;
import com.clinicmanagement.clinic.repository.ServicePriceRepository;
import com.clinicmanagement.clinical.dto.DoctorPillarDtos.CreateServiceOrderRequest;
import com.clinicmanagement.clinical.dto.DoctorPillarDtos.ServiceOrderDto;
import com.clinicmanagement.clinical.dto.DoctorPillarDtos.UpdateServiceOrderResultRequest;
import com.clinicmanagement.clinical.entity.Encounter;
import com.clinicmanagement.clinical.entity.ServiceOrder;
import com.clinicmanagement.clinical.repository.EncounterRepository;
import com.clinicmanagement.clinical.repository.ServiceOrderRepository;
import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.sequence.CodeSequenceService;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.patient.repository.PatientRepository;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@Transactional
public class ClinicalServiceOrderService {

    private final ServiceOrderRepository serviceOrderRepository;
    private final EncounterRepository encounterRepository;
    private final PatientRepository patientRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final ServicePriceRepository servicePriceRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final AuditLogRepository auditLogRepository;
    private final CodeSequenceService codeSequenceService;
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    public void setEventPublisher(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    public ClinicalServiceOrderService(
            ServiceOrderRepository serviceOrderRepository,
            EncounterRepository encounterRepository,
            PatientRepository patientRepository,
            StaffProfileRepository staffProfileRepository,
            ServiceItemRepository serviceItemRepository,
            ServicePriceRepository servicePriceRepository,
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            AuditLogRepository auditLogRepository,
            CodeSequenceService codeSequenceService
    ) {
        this.codeSequenceService = codeSequenceService;
        this.serviceOrderRepository = serviceOrderRepository;
        this.encounterRepository = encounterRepository;
        this.patientRepository = patientRepository;
        this.staffProfileRepository = staffProfileRepository;
        this.serviceItemRepository = serviceItemRepository;
        this.servicePriceRepository = servicePriceRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.auditLogRepository = auditLogRepository;
    }

    /**
     * Bác sĩ chỉ định dịch vụ kỹ thuật / cận lâm sàng (Lab test, Siêu âm, X-quang...)
     */
    public ServiceOrderDto createServiceOrder(CreateServiceOrderRequest request, String currentUserId, String currentUsername) {
        Encounter encounter = encounterRepository.findByIdAndDeletedAtIsNull(request.encounterId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ENCOUNTER_NOT_FOUND));

        if ("COMPLETED".equalsIgnoreCase(encounter.getStatus())) {
            throw new BusinessException(ErrorCode.ENCOUNTER_ALREADY_COMPLETED, "Ca khám đã hoàn tất và khóa bệnh án, không thể chỉ định thêm");
        }

        StaffProfile doctor = verifyAssignedDoctor(encounter, currentUserId, "Bác sĩ chỉ được chỉ định cận lâm sàng cho lượt khám do mình phụ trách");

        Patient patient = patientRepository.findByIdAndDeletedAtIsNull(encounter.getPatientId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PATIENT_NOT_FOUND));

        ServiceItem serviceItem = serviceItemRepository.findById(request.serviceId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy dịch vụ: " + request.serviceId()));

        BigDecimal price = servicePriceRepository.findFirstByServiceIdAndActiveTrueOrderByEffectiveFromDesc(serviceItem.getId())
                .map(ServicePrice::getPrice)
                .orElse(BigDecimal.valueOf(150000));

        ServiceOrder order = new ServiceOrder();
        order.setOrderCode(generateOrderCode());
        order.setEncounterId(encounter.getId());
        order.setPatientId(patient.getId());
        order.setDoctorId(doctor.getId());
        order.setServiceId(serviceItem.getId());
        order.setServiceName(serviceItem.getName());
        order.setPrice(price);
        order.setPriority(request.priority() != null ? request.priority() : "ROUTINE");
        order.setNotes(request.notes());
        order.setStatus("PENDING");

        ServiceOrder saved = serviceOrderRepository.save(order);

        // Báo module viện phí đồng bộ hóa đơn chưa thanh toán của đúng lượt khám này
        publishBillingChanged(encounter.getId());

        recordAudit(currentUserId, currentUsername, "CREATE_SERVICE_ORDER", "service_orders", saved.getId(),
                "Chỉ định dịch vụ " + serviceItem.getName() + " cho ca khám " + encounter.getEncounterCode());

        return mapToDto(saved, patient, doctor);
    }

    /**
     * Lấy danh sách các chỉ định kỹ thuật của một ca khám
     */
    @Transactional(readOnly = true)
    public List<ServiceOrderDto> getServiceOrdersByEncounterId(String encounterId) {
        return serviceOrderRepository.findByEncounterIdOrderByCreatedAtDesc(encounterId).stream()
                .map(order -> {
                    Patient patient = patientRepository.findByIdAndDeletedAtIsNull(order.getPatientId()).orElse(null);
                    StaffProfile doctor = staffProfileRepository.findById(order.getDoctorId()).orElse(null);
                    return mapToDto(order, patient, doctor);
                })
                .toList();
    }

    /**
     * Cập nhật kết quả chỉ định cận lâm sàng (do Bác sĩ phụ trách nhập)
     */
    public ServiceOrderDto updateServiceOrderResult(String orderId, UpdateServiceOrderResultRequest request, String currentUserId, String currentUsername) {
        ServiceOrder order = serviceOrderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy chỉ định dịch vụ"));

        if ("CANCELLED".equalsIgnoreCase(order.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Chỉ định dịch vụ đã bị hủy, không thể nhập kết quả");
        }

        Encounter encounter = encounterRepository.findByIdAndDeletedAtIsNull(order.getEncounterId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ENCOUNTER_NOT_FOUND));
        if ("COMPLETED".equalsIgnoreCase(encounter.getStatus())) {
            throw new BusinessException(ErrorCode.ENCOUNTER_ALREADY_COMPLETED, "Ca khám đã hoàn tất và khóa bệnh án, không thể chỉnh sửa kết quả chỉ định");
        }
        StaffProfile currentDoctor = verifyAssignedDoctor(encounter, currentUserId, "Chỉ bác sĩ phụ trách mới được nhập kết quả cho ca khám này");

        if (request.results() != null) {
            order.setResults(request.results());
        }
        if (request.conclusion() != null) {
            order.setConclusion(request.conclusion());
        }
        if (request.status() != null) {
            order.setStatus(request.status());
        } else {
            order.setStatus("COMPLETED");
        }

        order.setPerformedAt(LocalDateTime.now());
        order.setPerformedBy(currentDoctor.getId());

        ServiceOrder saved = serviceOrderRepository.save(order);

        recordAudit(currentUserId, currentUsername, "UPDATE_SERVICE_ORDER_RESULT", "service_orders", saved.getId(),
                "Cập nhật kết quả chỉ định " + saved.getOrderCode() + ": " + saved.getConclusion());

        Patient patient = patientRepository.findByIdAndDeletedAtIsNull(saved.getPatientId()).orElse(null);
        StaffProfile doctor = staffProfileRepository.findById(saved.getDoctorId()).orElse(null);
        return mapToDto(saved, patient, doctor);
    }

    /**
     * Hủy chỉ định cận lâm sàng (khi chưa thực hiện)
     */
    public void deleteServiceOrder(String orderId, String currentUserId, String currentUsername) {
        ServiceOrder order = serviceOrderRepository.findById(orderId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy chỉ định dịch vụ"));

        Encounter encounter = encounterRepository.findByIdAndDeletedAtIsNull(order.getEncounterId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ENCOUNTER_NOT_FOUND));
        if ("COMPLETED".equalsIgnoreCase(encounter.getStatus())) {
            throw new BusinessException(ErrorCode.ENCOUNTER_ALREADY_COMPLETED, "Ca khám đã hoàn tất và khóa bệnh án, không thể hủy chỉ định");
        }
        verifyAssignedDoctor(encounter, currentUserId, "Chỉ bác sĩ phụ trách mới được hủy chỉ định của ca khám này");

        if ("COMPLETED".equalsIgnoreCase(order.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Dịch vụ đã hoàn tất thực hiện và có kết quả, không thể hủy");
        }
        if ("PAID".equalsIgnoreCase(order.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Bệnh nhân đã thanh toán chỉ định này, không thể hủy (cần làm thủ tục hoàn tiền)");
        }

        order.setStatus("CANCELLED");
        serviceOrderRepository.save(order);
        publishBillingChanged(order.getEncounterId());

        recordAudit(currentUserId, currentUsername, "CANCEL_SERVICE_ORDER", "service_orders", order.getId(),
                "Hủy chỉ định dịch vụ " + order.getOrderCode());
    }

    private StaffProfile verifyAssignedDoctor(Encounter encounter, String currentUserId, String deniedMessage) {
        StaffProfile currentDoctor = staffProfileRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DOCTOR_NOT_FOUND, "Chỉ bác sĩ mới có quyền thực hiện thao tác này"));
        if (!encounter.getDoctorId().equals(currentDoctor.getId())) {
            throw new BusinessException(ErrorCode.DATA_OWNERSHIP_VIOLATION, deniedMessage);
        }
        return currentDoctor;
    }

    /**
     * Thông báo module viện phí đồng bộ hóa đơn của lượt khám (chạy đồng bộ trong cùng transaction).
     * Viện phí tự gom phí khám + chỉ định vào đúng hóa đơn của lượt khám này, không gắn nhầm hóa đơn khác.
     */
    private void publishBillingChanged(String encounterId) {
        if (eventPublisher != null && encounterId != null) {
            eventPublisher.publishEvent(new EncounterBillingChangedEvent(encounterId));
        }
    }

    /** Thu ngân thu tiền xong: các chỉ định nằm trong hóa đơn chuyển sang PAID để khoa CLS thực hiện. */
    @EventListener
    public void onInvoicePaid(InvoicePaidEvent event) {
        if (event.serviceOrderIds() == null || event.serviceOrderIds().isEmpty()) {
            return;
        }
        serviceOrderRepository.findAllById(event.serviceOrderIds()).stream()
                .filter(o -> "PENDING".equalsIgnoreCase(o.getStatus()))
                .forEach(o -> {
                    o.setStatus("PAID");
                    serviceOrderRepository.save(o);
                });
    }

    private ServiceOrderDto mapToDto(ServiceOrder order, Patient patient, StaffProfile doctor) {
        return new ServiceOrderDto(
                order.getId(),
                order.getOrderCode(),
                order.getEncounterId(),
                order.getPatientId(),
                patient != null ? patient.getFullName() : "",
                patient != null ? patient.getPatientCode() : "",
                order.getDoctorId(),
                doctor != null ? doctor.getFullName() : "",
                order.getServiceId(),
                order.getServiceName(),
                order.getPrice(),
                order.getPriority(),
                order.getNotes(),
                order.getStatus(),
                order.getResults(),
                order.getConclusion(),
                order.getPerformedBy(),
                order.getPerformedAt(),
                order.getCreatedAt()
        );
    }

    private String generateOrderCode() {
        String dateStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        return codeSequenceService.nextCode("CD-" + dateStr + "-", 3, serviceOrderRepository::existsByOrderCode);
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

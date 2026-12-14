package com.clinicmanagement.inventory.service;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.inventory.dto.PharmacyDtos.MedicineDetailResponse;
import com.clinicmanagement.inventory.dto.PharmacyDtos.MedicineRequest;
import com.clinicmanagement.inventory.dto.PharmacyDtos.MedicineStockResponse;
import com.clinicmanagement.inventory.entity.Medicine;
import com.clinicmanagement.inventory.entity.MedicineBatch;
import com.clinicmanagement.inventory.repository.MedicineBatchRepository;
import com.clinicmanagement.inventory.repository.MedicineRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Quản lý danh mục thuốc của Dược sĩ. Tồn kho KHÔNG được sửa trực tiếp ở đây -
 * chỉ thay đổi qua nhập kho / xuất kho / điều chỉnh kiểm kê (StockService).
 */
@Service
public class PharmacyMedicineService {

    private final MedicineRepository medicineRepository;
    private final MedicineBatchRepository batchRepository;
    private final PharmacyMapper mapper;
    private final PharmacyAuditService auditService;

    public PharmacyMedicineService(MedicineRepository medicineRepository,
                                   MedicineBatchRepository batchRepository,
                                   PharmacyMapper mapper,
                                   PharmacyAuditService auditService) {
        this.medicineRepository = medicineRepository;
        this.batchRepository = batchRepository;
        this.mapper = mapper;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<MedicineStockResponse> search(String keyword, Boolean active, Pageable pageable) {
        Page<Medicine> page = medicineRepository.search(SupplierService.blankToNull(keyword), active, pageable);
        List<MedicineStockResponse> content = toStockList(page.getContent());
        return PageResponse.from(new PageImpl<>(content, pageable, page.getTotalElements()));
    }

    @Transactional(readOnly = true)
    public MedicineDetailResponse getDetail(String id) {
        Medicine medicine = find(id);
        List<MedicineBatch> batches = batchRepository.findByMedicineIdOrderByExpiryDateAsc(id);
        List<MedicineBatch> active = batches.stream().filter(b -> MedicineBatch.STATUS_ACTIVE.equals(b.getStatus())).toList();
        return new MedicineDetailResponse(
                mapper.toStock(medicine, active, PharmacyMapper.today()),
                mapper.toBatches(batches)
        );
    }

    /** Thuốc đang kinh doanh có tồn dùng được <= mức tồn tối thiểu, sắp xếp thiếu nhiều nhất lên đầu. */
    @Transactional(readOnly = true)
    public List<MedicineStockResponse> lowStock() {
        return toStockList(medicineRepository.findByActiveTrue()).stream()
                .filter(MedicineStockResponse::lowStock)
                .sorted(Comparator.comparingDouble(m ->
                        m.minStockAlert() == 0 ? 0 : (double) m.usableStock() / m.minStockAlert()))
                .toList();
    }

    @Transactional
    public MedicineStockResponse create(MedicineRequest request) {
        String code = request.code().trim().toUpperCase();
        if (medicineRepository.existsByCode(code)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Mã thuốc " + code + " đã tồn tại trong danh mục");
        }
        Medicine medicine = new Medicine();
        medicine.setCode(code);
        apply(medicine, request);
        medicine.setCurrentStock(BigDecimal.ZERO);
        medicine.setActive(true);
        medicine = medicineRepository.save(medicine);

        auditService.record("MEDICINE_CREATE", "medicines", medicine.getId(), null, snapshot(medicine));
        return mapper.toStock(medicine, List.of(), PharmacyMapper.today());
    }

    @Transactional
    public MedicineStockResponse update(String id, MedicineRequest request) {
        Medicine medicine = find(id);
        String code = request.code().trim().toUpperCase();
        if (!code.equals(medicine.getCode()) && medicineRepository.existsByCode(code)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Mã thuốc " + code + " đã tồn tại trong danh mục");
        }
        Map<String, Object> before = snapshot(medicine);
        medicine.setCode(code);
        apply(medicine, request);
        medicine = medicineRepository.save(medicine);

        auditService.record("MEDICINE_UPDATE", "medicines", medicine.getId(), before, snapshot(medicine));
        return toStockList(List.of(medicine)).get(0);
    }

    @Transactional
    public MedicineStockResponse setActive(String id, boolean active) {
        Medicine medicine = find(id);
        medicine.setActive(active);
        medicine = medicineRepository.save(medicine);
        auditService.record(active ? "MEDICINE_ACTIVATE" : "MEDICINE_DEACTIVATE", "medicines", medicine.getId(),
                null, Map.of("active", active));
        return toStockList(List.of(medicine)).get(0);
    }

    // ---------- Hỗ trợ ----------

    private List<MedicineStockResponse> toStockList(List<Medicine> medicines) {
        if (medicines.isEmpty()) return List.of();
        LocalDate today = PharmacyMapper.today();
        Map<String, List<MedicineBatch>> batchesByMedicine = batchRepository
                .findByMedicineIdInAndStatus(medicines.stream().map(Medicine::getId).toList(), MedicineBatch.STATUS_ACTIVE)
                .stream()
                .collect(Collectors.groupingBy(MedicineBatch::getMedicineId));
        return medicines.stream()
                .map(m -> mapper.toStock(m, batchesByMedicine.getOrDefault(m.getId(), List.of()), today))
                .toList();
    }

    private Medicine find(String id) {
        return medicineRepository.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.MEDICINE_NOT_FOUND));
    }

    private static void apply(Medicine m, MedicineRequest r) {
        m.setName(r.name().trim());
        m.setGenericName(r.genericName().trim());
        m.setRegistrationNumber(SupplierService.blankToNull(r.registrationNumber()));
        m.setUnit(r.unit());
        m.setUnitPrice(r.unitPrice());
        m.setMinStockAlert(BigDecimal.valueOf(r.minStockAlert()));
        m.setPrescriptionRequired(Boolean.TRUE.equals(r.prescriptionRequired()));
    }

    private static Map<String, Object> snapshot(Medicine m) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("code", m.getCode());
        map.put("name", m.getName());
        map.put("genericName", m.getGenericName());
        map.put("unit", m.getUnit());
        map.put("unitPrice", m.getUnitPrice());
        map.put("minStockAlert", m.getMinStockAlert());
        map.put("prescriptionRequired", m.isPrescriptionRequired());
        return map;
    }
}

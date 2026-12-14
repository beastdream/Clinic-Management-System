package com.clinicmanagement.inventory.service;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.inventory.dto.PharmacyDtos.SupplierRequest;
import com.clinicmanagement.inventory.dto.PharmacyDtos.SupplierResponse;
import com.clinicmanagement.inventory.entity.Supplier;
import com.clinicmanagement.inventory.repository.SupplierRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class SupplierService {

    private final SupplierRepository supplierRepository;
    private final PharmacyMapper mapper;
    private final PharmacyAuditService auditService;

    public SupplierService(SupplierRepository supplierRepository, PharmacyMapper mapper, PharmacyAuditService auditService) {
        this.supplierRepository = supplierRepository;
        this.mapper = mapper;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public PageResponse<SupplierResponse> search(String keyword, Boolean active, Pageable pageable) {
        return PageResponse.from(supplierRepository.search(blankToNull(keyword), active, pageable).map(mapper::toSupplier));
    }

    @Transactional(readOnly = true)
    public List<SupplierResponse> listActive() {
        return supplierRepository.findByActiveTrueOrderByNameAsc().stream().map(mapper::toSupplier).toList();
    }

    @Transactional
    public SupplierResponse create(SupplierRequest request, String userId) {
        String code = request.code().trim().toUpperCase();
        if (supplierRepository.existsByCode(code)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Mã nhà cung cấp " + code + " đã tồn tại");
        }
        Supplier supplier = new Supplier();
        supplier.setCode(code);
        apply(supplier, request);
        supplier.setActive(true);
        supplier.setCreatedBy(userId);
        supplier.setUpdatedBy(userId);
        supplier = supplierRepository.save(supplier);
        auditService.record("SUPPLIER_CREATE", "suppliers", supplier.getId(), null,
                Map.of("code", supplier.getCode(), "name", supplier.getName()));
        return mapper.toSupplier(supplier);
    }

    @Transactional
    public SupplierResponse update(String id, SupplierRequest request, String userId) {
        Supplier supplier = find(id);
        String code = request.code().trim().toUpperCase();
        if (!code.equals(supplier.getCode()) && supplierRepository.existsByCode(code)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Mã nhà cung cấp " + code + " đã tồn tại");
        }
        String oldName = supplier.getName();
        supplier.setCode(code);
        apply(supplier, request);
        supplier.setUpdatedBy(userId);
        supplier = supplierRepository.save(supplier);
        auditService.record("SUPPLIER_UPDATE", "suppliers", supplier.getId(),
                Map.of("name", oldName), Map.of("name", supplier.getName()));
        return mapper.toSupplier(supplier);
    }

    @Transactional
    public SupplierResponse setActive(String id, boolean active, String userId) {
        Supplier supplier = find(id);
        supplier.setActive(active);
        supplier.setUpdatedBy(userId);
        supplier = supplierRepository.save(supplier);
        auditService.record(active ? "SUPPLIER_ACTIVATE" : "SUPPLIER_DEACTIVATE", "suppliers", supplier.getId(),
                null, Map.of("active", active));
        return mapper.toSupplier(supplier);
    }

    private Supplier find(String id) {
        return supplierRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy nhà cung cấp"));
    }

    private static void apply(Supplier s, SupplierRequest r) {
        s.setName(r.name().trim());
        s.setTaxCode(blankToNull(r.taxCode()));
        s.setPhone(blankToNull(r.phone()));
        s.setEmail(blankToNull(r.email()));
        s.setAddress(blankToNull(r.address()));
        s.setContactPerson(blankToNull(r.contactPerson()));
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

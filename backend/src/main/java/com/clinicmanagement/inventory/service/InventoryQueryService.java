package com.clinicmanagement.inventory.service;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.inventory.dto.PharmacyDtos.*;
import com.clinicmanagement.inventory.entity.InventoryTransaction;
import com.clinicmanagement.inventory.entity.MedicineBatch;
import com.clinicmanagement.inventory.entity.PurchaseOrder;
import com.clinicmanagement.inventory.repository.DispensingPrescriptionRepository;
import com.clinicmanagement.inventory.repository.InventoryTransactionRepository;
import com.clinicmanagement.inventory.repository.MedicineBatchRepository;
import com.clinicmanagement.inventory.repository.MedicineRepository;
import com.clinicmanagement.inventory.repository.PurchaseOrderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tra cứu lô thuốc, cảnh báo hạn dùng, thẻ kho và số liệu tổng quan cho Dược sĩ.
 */
@Service
public class InventoryQueryService {

    private static final Set<String> BATCH_STATUSES = Set.of(
            MedicineBatch.STATUS_ACTIVE, MedicineBatch.STATUS_DEPLETED, MedicineBatch.STATUS_EXPIRED);

    private final MedicineBatchRepository batchRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final MedicineRepository medicineRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PharmacyMedicineService medicineService;
    private final PharmacyMapper mapper;
    private final DispensingPrescriptionRepository dispensingRepository;

    public InventoryQueryService(MedicineBatchRepository batchRepository,
                                 InventoryTransactionRepository transactionRepository,
                                 MedicineRepository medicineRepository,
                                 PurchaseOrderRepository purchaseOrderRepository,
                                 PharmacyMedicineService medicineService,
                                 PharmacyMapper mapper,
                                 DispensingPrescriptionRepository dispensingRepository) {
        this.batchRepository = batchRepository;
        this.transactionRepository = transactionRepository;
        this.medicineRepository = medicineRepository;
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.medicineService = medicineService;
        this.mapper = mapper;
        this.dispensingRepository = dispensingRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<BatchResponse> searchBatches(String medicineId, String status, String keyword, Pageable pageable) {
        String normalizedStatus = SupplierService.blankToNull(status);
        if (normalizedStatus != null && !BATCH_STATUSES.contains(normalizedStatus)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Trạng thái lô không hợp lệ");
        }
        Page<MedicineBatch> page = batchRepository.search(SupplierService.blankToNull(medicineId), normalizedStatus,
                SupplierService.blankToNull(keyword), pageable);
        return PageResponse.from(new PageImpl<>(mapper.toBatches(page.getContent()), pageable, page.getTotalElements()));
    }

    @Transactional(readOnly = true)
    public BatchResponse getBatch(String id) {
        return batchRepository.findById(id)
                .map(mapper::toBatch)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy lô thuốc"));
    }

    @Transactional(readOnly = true)
    public ExpiryAlertResponse expiryAlerts(int withinDays) {
        int days = Math.max(1, Math.min(withinDays, 365));
        LocalDate today = PharmacyMapper.today();
        return new ExpiryAlertResponse(
                days,
                mapper.toBatches(batchRepository.findExpiringBetween(today, today.plusDays(days))),
                mapper.toBatches(batchRepository.findExpiredWithStock(today))
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionResponse> searchTransactions(String medicineId, String batchId, String type, Pageable pageable) {
        Page<InventoryTransaction> page = transactionRepository.search(
                SupplierService.blankToNull(medicineId), SupplierService.blankToNull(batchId),
                SupplierService.blankToNull(type), pageable);
        Set<String> batchIds = page.getContent().stream().map(InventoryTransaction::getBatchId).collect(Collectors.toSet());
        Map<String, MedicineBatch> batches = batchRepository.findAllById(batchIds).stream()
                .collect(Collectors.toMap(MedicineBatch::getId, Function.identity()));
        return PageResponse.from(new PageImpl<>(mapper.toTransactions(page.getContent(), batches), pageable, page.getTotalElements()));
    }

    @Transactional(readOnly = true)
    public PharmacyDashboardResponse dashboard() {
        LocalDate today = PharmacyMapper.today();
        List<MedicineBatch> expiring = batchRepository.findExpiringBetween(today, today.plusDays(PharmacyMapper.NEAR_EXPIRY_DAYS));
        List<MedicineBatch> expired = batchRepository.findExpiredWithStock(today);
        List<MedicineStockResponse> lowStock = medicineService.lowStock();
        Number stockValue = batchRepository.sumUsableStockValue(today);

        return new PharmacyDashboardResponse(
                medicineRepository.countByActiveTrue(),
                lowStock.size(),
                expiring.size(),
                expired.size(),
                purchaseOrderRepository.countByStatus(PurchaseOrder.STATUS_DRAFT),
                dispensingRepository.countPendingDispensing(),
                transactionRepository.countByTransactionTypeAndCreatedAtGreaterThanEqual(
                        InventoryTransaction.TYPE_IMPORT,
                        today.atStartOfDay(PharmacyMapper.CLINIC_ZONE).toInstant()),
                stockValue != null ? new BigDecimal(stockValue.toString()) : BigDecimal.ZERO,
                mapper.toBatches(expiring.stream().limit(8).toList()),
                lowStock.stream().limit(8).toList()
        );
    }
}

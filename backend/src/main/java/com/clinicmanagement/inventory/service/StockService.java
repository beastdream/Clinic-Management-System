package com.clinicmanagement.inventory.service;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.inventory.dto.PharmacyDtos.AdjustmentRequest;
import com.clinicmanagement.inventory.dto.PharmacyDtos.FefoAllocationLine;
import com.clinicmanagement.inventory.dto.PharmacyDtos.FefoPreviewResponse;
import com.clinicmanagement.inventory.entity.InventoryTransaction;
import com.clinicmanagement.inventory.entity.Medicine;
import com.clinicmanagement.inventory.entity.MedicineBatch;
import com.clinicmanagement.inventory.repository.InventoryTransactionRepository;
import com.clinicmanagement.inventory.repository.MedicineBatchRepository;
import com.clinicmanagement.inventory.repository.MedicineRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lõi nghiệp vụ tồn kho theo lô. MỌI thay đổi số lượng tồn đều phải đi qua service này.
 * <p>
 * Chống race condition bằng khóa bi quan theo thứ tự cố định: khóa dòng thuốc (medicines) trước,
 * sau đó mới khóa các lô (medicine_batches) - nhờ vậy các giao dịch trên cùng một thuốc được
 * tuần tự hóa và không bị deadlock. Lô còn có thêm @Version (khóa lạc quan) làm lớp bảo vệ thứ hai.
 */
@Service
public class StockService {

    private static final Logger log = LoggerFactory.getLogger(StockService.class);

    private final MedicineRepository medicineRepository;
    private final MedicineBatchRepository batchRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final PharmacyAuditService auditService;
    private final Clock clock;

    @Autowired
    public StockService(MedicineRepository medicineRepository,
                        MedicineBatchRepository batchRepository,
                        InventoryTransactionRepository transactionRepository,
                        PharmacyAuditService auditService) {
        this(medicineRepository, batchRepository, transactionRepository, auditService,
                Clock.system(PharmacyMapper.CLINIC_ZONE));
    }

    /** Dùng cho unit test (cố định ngày hiện tại). */
    StockService(MedicineRepository medicineRepository,
                 MedicineBatchRepository batchRepository,
                 InventoryTransactionRepository transactionRepository,
                 PharmacyAuditService auditService,
                 Clock clock) {
        this.medicineRepository = medicineRepository;
        this.batchRepository = batchRepository;
        this.transactionRepository = transactionRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    public record ReceiveBatchCommand(
            String medicineId,
            String batchCode,
            LocalDate manufactureDate,
            LocalDate expiryDate,
            BigDecimal importPrice,
            BigDecimal salePrice,
            int quantity,
            String supplierId,
            String purchaseOrderId,
            String performedBy
    ) {}

    // ==================== NHẬP KHO ====================

    /**
     * Nhập một lô vào kho. Nếu thuốc đã có lô trùng số lô thì cộng dồn (bắt buộc cùng hạn dùng).
     */
    @Transactional
    public MedicineBatch receiveBatch(ReceiveBatchCommand cmd) {
        if (cmd.quantity() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Số lượng nhập phải lớn hơn 0");
        }
        if (!cmd.expiryDate().isAfter(today())) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "Lô " + cmd.batchCode() + " đã hết hạn sử dụng, không thể nhập kho");
        }

        Medicine medicine = lockMedicine(cmd.medicineId());

        Optional<MedicineBatch> existing = batchRepository.findByMedicineIdAndBatchCodeForUpdate(cmd.medicineId(), cmd.batchCode());
        MedicineBatch batch;
        if (existing.isPresent()) {
            batch = existing.get();
            if (!batch.getExpiryDate().equals(cmd.expiryDate())) {
                throw new BusinessException(ErrorCode.CONFLICT,
                        "Lô " + cmd.batchCode() + " của thuốc " + medicine.getName() + " đã tồn tại với hạn dùng "
                                + batch.getExpiryDate() + ". Vui lòng kiểm tra lại số lô hoặc hạn dùng");
            }
            if (MedicineBatch.STATUS_EXPIRED.equals(batch.getStatus())) {
                throw new BusinessException(ErrorCode.CONFLICT,
                        "Lô " + cmd.batchCode() + " đã bị hủy do hết hạn, không thể nhập thêm");
            }
            batch.setInitialQuantity(batch.getInitialQuantity() + cmd.quantity());
            batch.setCurrentQuantity(batch.getCurrentQuantity() + cmd.quantity());
            batch.setStatus(MedicineBatch.STATUS_ACTIVE);
        } else {
            batch = new MedicineBatch();
            batch.setMedicineId(cmd.medicineId());
            batch.setBatchCode(cmd.batchCode());
            batch.setSupplierId(cmd.supplierId());
            batch.setPurchaseOrderId(cmd.purchaseOrderId());
            batch.setManufactureDate(cmd.manufactureDate());
            batch.setExpiryDate(cmd.expiryDate());
            batch.setImportPrice(cmd.importPrice() != null ? cmd.importPrice() : BigDecimal.ZERO);
            batch.setSalePrice(cmd.salePrice());
            batch.setInitialQuantity(cmd.quantity());
            batch.setCurrentQuantity(cmd.quantity());
            batch.setStatus(MedicineBatch.STATUS_ACTIVE);
        }
        batch = batchRepository.save(batch);

        recordTransaction(batch, InventoryTransaction.TYPE_IMPORT, cmd.quantity(),
                InventoryTransaction.REF_PURCHASE_ORDER, cmd.purchaseOrderId(), null, cmd.performedBy());
        changeMedicineStock(medicine, cmd.quantity());
        return batch;
    }

    // ==================== XUẤT KHO FEFO ====================

    /**
     * Xuất kho theo FEFO. Thiếu tồn -> ném INSUFFICIENT_MEDICINE_STOCK và rollback toàn bộ transaction.
     * Dùng chung cho cấp phát thuốc theo đơn (sẽ nối vào sau khi phân hệ Bác sĩ/Thu ngân hoàn thiện).
     */
    @Transactional
    public List<FefoAllocationLine> deductFefo(String medicineId, int quantity,
                                               String referenceType, String referenceId,
                                               String reason, String performedBy) {
        if (quantity <= 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Số lượng xuất phải lớn hơn 0");
        }
        LocalDate today = today();
        Medicine medicine = lockMedicine(medicineId);
        List<MedicineBatch> batches = batchRepository.findUsableBatchesForUpdate(medicineId, today);
        List<FefoAllocator.Allocation> allocations = FefoAllocator.allocate(batches, quantity, today);

        int available = FefoAllocator.totalUsable(batches, today);
        if (FefoAllocator.totalAllocated(allocations) < quantity) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_MEDICINE_STOCK,
                    "Thuốc " + medicine.getName() + " chỉ còn " + available + " " + medicine.getUnit()
                            + " còn hạn dùng, không đủ để xuất " + quantity);
        }

        List<FefoAllocationLine> lines = allocations.stream().map(a -> {
            MedicineBatch b = a.batch();
            b.setCurrentQuantity(b.getCurrentQuantity() - a.quantity());
            if (b.getCurrentQuantity() == 0) {
                b.setStatus(MedicineBatch.STATUS_DEPLETED);
            }
            batchRepository.save(b);
            recordTransaction(b, InventoryTransaction.TYPE_DISPENSE, -a.quantity(),
                    referenceType, referenceId, reason, performedBy);
            return new FefoAllocationLine(b.getId(), b.getBatchCode(), b.getExpiryDate(), a.quantity());
        }).toList();

        changeMedicineStock(medicine, -quantity);
        log.info("Xuất kho FEFO thuốc [{}] x{} từ {} lô, tham chiếu {}:{}",
                medicine.getCode(), quantity, lines.size(), referenceType, referenceId);
        return lines;
    }

    /** Xem trước phân bổ FEFO (không khóa, không thay đổi dữ liệu). */
    @Transactional(readOnly = true)
    public FefoPreviewResponse previewFefo(String medicineId, int quantity) {
        if (quantity <= 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Số lượng phải lớn hơn 0");
        }
        Medicine medicine = medicineRepository.findById(medicineId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEDICINE_NOT_FOUND));
        LocalDate today = today();
        List<MedicineBatch> batches = batchRepository.findUsableBatches(medicineId, today);
        List<FefoAllocator.Allocation> allocations = FefoAllocator.allocate(batches, quantity, today);
        int available = FefoAllocator.totalUsable(batches, today);
        return new FefoPreviewResponse(
                medicine.getId(), medicine.getName(), medicine.getUnit(), quantity, available,
                FefoAllocator.totalAllocated(allocations) >= quantity,
                allocations.stream()
                        .map(a -> new FefoAllocationLine(a.batch().getId(), a.batch().getBatchCode(),
                                a.batch().getExpiryDate(), a.quantity()))
                        .toList()
        );
    }

    // ==================== KIỂM KÊ / ĐIỀU CHỈNH ====================

    /**
     * Điều chỉnh tồn của một lô (kiểm kê thừa/thiếu, hủy lô hết hạn). Bắt buộc có lý do, luôn ghi audit.
     */
    @Transactional
    public MedicineBatch adjust(AdjustmentRequest request, String performedBy) {
        String medicineId = batchRepository.findMedicineIdById(request.batchId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy lô thuốc"));
        Medicine medicine = lockMedicine(medicineId);
        MedicineBatch batch = batchRepository.findByIdForUpdate(request.batchId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy lô thuốc"));

        LocalDate today = today();
        int before = batch.getCurrentQuantity();
        String statusBefore = batch.getStatus();
        int delta;

        switch (request.type()) {
            case InventoryTransaction.TYPE_ADJUST_IN -> {
                int qty = requireQuantity(request);
                if (MedicineBatch.STATUS_EXPIRED.equals(batch.getStatus()) || batch.isExpired(today)) {
                    throw new BusinessException(ErrorCode.INVALID_REQUEST,
                            "Không thể điều chỉnh tăng cho lô đã hết hạn sử dụng");
                }
                batch.setCurrentQuantity(before + qty);
                batch.setStatus(MedicineBatch.STATUS_ACTIVE);
                delta = qty;
            }
            case InventoryTransaction.TYPE_ADJUST_OUT -> {
                int qty = requireQuantity(request);
                if (qty > before) {
                    throw new BusinessException(ErrorCode.INSUFFICIENT_MEDICINE_STOCK,
                            "Lô " + batch.getBatchCode() + " chỉ còn " + before + " " + medicine.getUnit()
                                    + ", không thể điều chỉnh giảm " + qty);
                }
                batch.setCurrentQuantity(before - qty);
                if (batch.getCurrentQuantity() == 0) {
                    batch.setStatus(MedicineBatch.STATUS_DEPLETED);
                }
                delta = -qty;
            }
            case InventoryTransaction.TYPE_EXPIRE_WRITE_OFF -> {
                if (!batch.isExpired(today)) {
                    throw new BusinessException(ErrorCode.INVALID_REQUEST,
                            "Chỉ được hủy lô đã quá hạn sử dụng. Thuốc hư hỏng/thất thoát vui lòng dùng \"Điều chỉnh giảm\"");
                }
                if (before <= 0) {
                    throw new BusinessException(ErrorCode.INVALID_REQUEST, "Lô thuốc không còn tồn để hủy");
                }
                batch.setCurrentQuantity(0);
                batch.setStatus(MedicineBatch.STATUS_EXPIRED);
                delta = -before;
            }
            default -> throw new BusinessException(ErrorCode.INVALID_REQUEST, "Loại điều chỉnh không hợp lệ");
        }

        batch = batchRepository.save(batch);
        recordTransaction(batch, request.type(), delta, InventoryTransaction.REF_ADJUSTMENT, null,
                request.reason().trim(), performedBy);
        changeMedicineStock(medicine, delta);

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("batchCode", batch.getBatchCode());
        oldValues.put("currentQuantity", before);
        oldValues.put("status", statusBefore);
        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("type", request.type());
        newValues.put("delta", delta);
        newValues.put("currentQuantity", batch.getCurrentQuantity());
        newValues.put("status", batch.getStatus());
        newValues.put("reason", request.reason().trim());
        auditService.record("INVENTORY_ADJUST", "medicine_batches", batch.getId(), oldValues, newValues);

        log.info("Điều chỉnh kho lô [{}] thuốc [{}]: {} -> {} ({})",
                batch.getBatchCode(), medicine.getCode(), before, batch.getCurrentQuantity(), request.type());
        return batch;
    }

    // ==================== HỖ TRỢ ====================

    private Medicine lockMedicine(String medicineId) {
        return medicineRepository.findByIdForUpdate(medicineId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEDICINE_NOT_FOUND));
    }

    private static int requireQuantity(AdjustmentRequest request) {
        if (request.quantity() == null || request.quantity() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Vui lòng nhập số lượng điều chỉnh lớn hơn 0");
        }
        return request.quantity();
    }

    private void changeMedicineStock(Medicine medicine, int delta) {
        BigDecimal current = medicine.getCurrentStock() != null ? medicine.getCurrentStock() : BigDecimal.ZERO;
        BigDecimal updated = current.add(BigDecimal.valueOf(delta));
        if (updated.signum() < 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_MEDICINE_STOCK,
                    "Tồn kho thuốc " + medicine.getName() + " không thể âm");
        }
        medicine.setCurrentStock(updated);
        medicineRepository.save(medicine);
    }

    private void recordTransaction(MedicineBatch batch, String type, int signedQuantity,
                                   String referenceType, String referenceId, String reason, String performedBy) {
        InventoryTransaction tx = new InventoryTransaction();
        tx.setMedicineId(batch.getMedicineId());
        tx.setBatchId(batch.getId());
        tx.setTransactionType(type);
        tx.setQuantity(signedQuantity);
        tx.setBalanceAfter(batch.getCurrentQuantity());
        tx.setReferenceType(referenceType);
        tx.setReferenceId(referenceId);
        tx.setReason(reason);
        tx.setPerformedBy(performedBy);
        transactionRepository.save(tx);
    }
}

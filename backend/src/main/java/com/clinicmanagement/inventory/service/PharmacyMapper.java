package com.clinicmanagement.inventory.service;

import com.clinicmanagement.inventory.dto.PharmacyDtos.*;
import com.clinicmanagement.inventory.entity.*;
import com.clinicmanagement.inventory.repository.MedicineRepository;
import com.clinicmanagement.inventory.repository.SupplierRepository;
import com.clinicmanagement.staff.entity.StaffProfile;
import com.clinicmanagement.staff.repository.StaffProfileRepository;
import com.clinicmanagement.user.entity.User;
import com.clinicmanagement.user.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Chuyển đổi entity kho dược sang DTO, tra cứu tên thuốc / nhà cung cấp / nhân viên theo lô.
 */
@Component
public class PharmacyMapper {

    public static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    public static final int NEAR_EXPIRY_DAYS = 90;

    private final MedicineRepository medicineRepository;
    private final SupplierRepository supplierRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final UserRepository userRepository;

    public PharmacyMapper(MedicineRepository medicineRepository,
                          SupplierRepository supplierRepository,
                          StaffProfileRepository staffProfileRepository,
                          UserRepository userRepository) {
        this.medicineRepository = medicineRepository;
        this.supplierRepository = supplierRepository;
        this.staffProfileRepository = staffProfileRepository;
        this.userRepository = userRepository;
    }

    public static LocalDate today() {
        return LocalDate.now(CLINIC_ZONE);
    }

    // ---------- Lookup hàng loạt ----------

    public Map<String, Medicine> medicinesById(Collection<String> ids) {
        Set<String> distinct = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (distinct.isEmpty()) return Map.of();
        return medicineRepository.findAllById(distinct).stream()
                .collect(Collectors.toMap(Medicine::getId, Function.identity()));
    }

    public Map<String, Supplier> suppliersById(Collection<String> ids) {
        Set<String> distinct = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (distinct.isEmpty()) return Map.of();
        return supplierRepository.findAllById(distinct).stream()
                .collect(Collectors.toMap(Supplier::getId, Function.identity()));
    }

    /** Tên hiển thị của nhân viên (họ tên hồ sơ nhân sự, nếu không có thì username). */
    public Map<String, String> staffNamesByUserId(Collection<String> userIds) {
        Map<String, String> result = new HashMap<>();
        for (String userId : new HashSet<>(userIds)) {
            if (userId == null) continue;
            String name = staffProfileRepository.findByUserId(userId)
                    .map(StaffProfile::getFullName)
                    .orElseGet(() -> userRepository.findById(userId).map(User::getUsername).orElse(null));
            if (name != null) result.put(userId, name);
        }
        return result;
    }

    // ---------- Nhà cung cấp ----------

    public SupplierResponse toSupplier(Supplier s) {
        return new SupplierResponse(s.getId(), s.getCode(), s.getName(), s.getTaxCode(), s.getPhone(),
                s.getEmail(), s.getAddress(), s.getContactPerson(), s.isActive(), s.getCreatedAt());
    }

    // ---------- Lô thuốc ----------

    public List<BatchResponse> toBatches(List<MedicineBatch> batches) {
        Map<String, Medicine> medicines = medicinesById(batches.stream().map(MedicineBatch::getMedicineId).toList());
        Map<String, Supplier> suppliers = suppliersById(batches.stream().map(MedicineBatch::getSupplierId).toList());
        LocalDate today = today();
        return batches.stream()
                .map(b -> toBatch(b, medicines.get(b.getMedicineId()), suppliers.get(b.getSupplierId()), today))
                .toList();
    }

    public BatchResponse toBatch(MedicineBatch b) {
        return toBatches(List.of(b)).get(0);
    }

    public BatchResponse toBatch(MedicineBatch b, Medicine m, Supplier s, LocalDate today) {
        long daysToExpiry = ChronoUnit.DAYS.between(today, b.getExpiryDate());
        String expiryState = daysToExpiry < 0 ? "EXPIRED" : daysToExpiry <= NEAR_EXPIRY_DAYS ? "NEAR_EXPIRY" : "OK";
        return new BatchResponse(
                b.getId(),
                b.getMedicineId(),
                m != null ? m.getCode() : null,
                m != null ? m.getName() : null,
                m != null ? m.getUnit() : null,
                b.getBatchCode(),
                b.getSupplierId(),
                s != null ? s.getName() : null,
                b.getPurchaseOrderId(),
                b.getManufactureDate(),
                b.getExpiryDate(),
                daysToExpiry,
                expiryState,
                b.getImportPrice(),
                b.getSalePrice(),
                b.getInitialQuantity(),
                b.getCurrentQuantity(),
                b.getStatus(),
                b.getCreatedAt()
        );
    }

    // ---------- Thuốc + tồn kho ----------

    /**
     * @param activeBatches các lô ACTIVE của thuốc (có thể gồm cả lô đã quá hạn chưa hủy)
     */
    public MedicineStockResponse toStock(Medicine m, List<MedicineBatch> activeBatches, LocalDate today) {
        int usable = 0;
        int expired = 0;
        int usableBatchCount = 0;
        LocalDate nearestExpiry = null;
        for (MedicineBatch b : activeBatches) {
            if (!MedicineBatch.STATUS_ACTIVE.equals(b.getStatus()) || b.getCurrentQuantity() <= 0) continue;
            if (b.isExpired(today)) {
                expired += b.getCurrentQuantity();
            } else {
                usable += b.getCurrentQuantity();
                usableBatchCount++;
                if (nearestExpiry == null || b.getExpiryDate().isBefore(nearestExpiry)) {
                    nearestExpiry = b.getExpiryDate();
                }
            }
        }
        int minStock = m.getMinStockAlert() != null ? m.getMinStockAlert().intValue() : 0;
        int total = m.getCurrentStock() != null ? m.getCurrentStock().intValue() : usable + expired;
        return new MedicineStockResponse(
                m.getId(), m.getCode(), m.getName(), m.getGenericName(), m.getRegistrationNumber(), m.getUnit(),
                m.getUnitPrice(), total, usable, expired, minStock,
                m.isActive() && usable <= minStock,
                m.isPrescriptionRequired(), m.isActive(), nearestExpiry, usableBatchCount
        );
    }

    // ---------- Thẻ kho ----------

    public List<TransactionResponse> toTransactions(List<InventoryTransaction> txs, Map<String, MedicineBatch> batchesById) {
        Map<String, Medicine> medicines = medicinesById(txs.stream().map(InventoryTransaction::getMedicineId).toList());
        Map<String, String> staffNames = staffNamesByUserId(txs.stream().map(InventoryTransaction::getPerformedBy).toList());
        return txs.stream().map(t -> {
            Medicine m = medicines.get(t.getMedicineId());
            MedicineBatch b = batchesById.get(t.getBatchId());
            return new TransactionResponse(
                    t.getId(), t.getMedicineId(),
                    m != null ? m.getCode() : null,
                    m != null ? m.getName() : null,
                    m != null ? m.getUnit() : null,
                    t.getBatchId(),
                    b != null ? b.getBatchCode() : null,
                    t.getTransactionType(), t.getQuantity(), t.getBalanceAfter(),
                    t.getReferenceType(), t.getReferenceId(), t.getReason(),
                    t.getPerformedBy() != null ? staffNames.getOrDefault(t.getPerformedBy(), "—") : "Hệ thống",
                    t.getCreatedAt()
            );
        }).toList();
    }

    // ---------- Phiếu nhập ----------

    public PurchaseOrderResponse toPurchaseOrder(PurchaseOrder po, boolean withItems) {
        Supplier supplier = supplierRepository.findById(po.getSupplierId()).orElse(null);
        Map<String, String> staffNames = staffNamesByUserId(
                Arrays.asList(po.getCreatedBy(), po.getReceivedBy()));

        List<PurchaseOrderItemResponse> items = List.of();
        if (withItems) {
            Map<String, Medicine> medicines = medicinesById(po.getItems().stream().map(PurchaseOrderItem::getMedicineId).toList());
            items = po.getItems().stream().map(i -> {
                Medicine m = medicines.get(i.getMedicineId());
                return new PurchaseOrderItemResponse(
                        i.getId(), i.getMedicineId(),
                        m != null ? m.getCode() : null,
                        m != null ? m.getName() : null,
                        m != null ? m.getUnit() : null,
                        i.getBatchCode(), i.getManufactureDate(), i.getExpiryDate(),
                        i.getQuantity(), i.getImportPrice(), i.getSalePrice(), i.getLineTotal());
            }).toList();
        }

        return new PurchaseOrderResponse(
                po.getId(), po.getPoCode(), po.getSupplierId(),
                supplier != null ? supplier.getName() : null,
                po.getVatInvoiceNo(), po.getOrderDate(), po.getStatus(), po.getTotalAmount(), po.getNotes(),
                po.getItems().size(),
                po.getReceivedAt(),
                po.getReceivedBy() != null ? staffNames.get(po.getReceivedBy()) : null,
                po.getCancelledAt(), po.getCancellationReason(),
                po.getCreatedBy() != null ? staffNames.get(po.getCreatedBy()) : null,
                po.getCreatedAt(),
                items
        );
    }
}

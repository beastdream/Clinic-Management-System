package com.clinicmanagement.inventory.service;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.common.sequence.CodeSequenceService;
import com.clinicmanagement.inventory.dto.PharmacyDtos.CreatePurchaseOrderRequest;
import com.clinicmanagement.inventory.dto.PharmacyDtos.PurchaseOrderItemRequest;
import com.clinicmanagement.inventory.dto.PharmacyDtos.PurchaseOrderResponse;
import com.clinicmanagement.inventory.entity.*;
import com.clinicmanagement.inventory.repository.MedicineBatchRepository;
import com.clinicmanagement.inventory.repository.MedicineRepository;
import com.clinicmanagement.inventory.repository.PurchaseOrderRepository;
import com.clinicmanagement.inventory.repository.SupplierRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Phiếu nhập kho dược phẩm theo Lô & Hạn dùng.
 * Tạo phiếu (DRAFT) -> Dược sĩ đối chiếu hàng thực nhận & hóa đơn VAT -> "Hoàn tất nhập kho" (RECEIVED).
 */
@Service
public class PurchaseOrderService {

    private static final Logger log = LoggerFactory.getLogger(PurchaseOrderService.class);

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final SupplierRepository supplierRepository;
    private final MedicineRepository medicineRepository;
    private final MedicineBatchRepository batchRepository;
    private final StockService stockService;
    private final PharmacyMapper mapper;
    private final PharmacyAuditService auditService;
    private final CodeSequenceService codeSequenceService;

    public PurchaseOrderService(PurchaseOrderRepository purchaseOrderRepository,
                                SupplierRepository supplierRepository,
                                MedicineRepository medicineRepository,
                                MedicineBatchRepository batchRepository,
                                StockService stockService,
                                PharmacyMapper mapper,
                                PharmacyAuditService auditService,
                                CodeSequenceService codeSequenceService) {
        this.purchaseOrderRepository = purchaseOrderRepository;
        this.supplierRepository = supplierRepository;
        this.medicineRepository = medicineRepository;
        this.batchRepository = batchRepository;
        this.stockService = stockService;
        this.mapper = mapper;
        this.auditService = auditService;
        this.codeSequenceService = codeSequenceService;
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchaseOrderResponse> search(String status, String supplierId, LocalDate fromDate,
                                                      LocalDate toDate, String keyword, Pageable pageable) {
        return PageResponse.from(purchaseOrderRepository
                .search(SupplierService.blankToNull(status), SupplierService.blankToNull(supplierId),
                        fromDate, toDate, SupplierService.blankToNull(keyword), pageable)
                .map(po -> mapper.toPurchaseOrder(po, false)));
    }

    @Transactional(readOnly = true)
    public PurchaseOrderResponse get(String id) {
        return mapper.toPurchaseOrder(find(id), true);
    }

    @Transactional
    public PurchaseOrderResponse create(CreatePurchaseOrderRequest request, String userId) {
        Supplier supplier = supplierRepository.findById(request.supplierId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy nhà cung cấp"));
        if (!supplier.isActive()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "Nhà cung cấp " + supplier.getName() + " đã ngừng hợp tác, không thể lập phiếu nhập");
        }

        LocalDate today = PharmacyMapper.today();
        LocalDate orderDate = request.orderDate() != null ? request.orderDate() : today;
        if (orderDate.isAfter(today)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Ngày nhập không được ở tương lai");
        }

        PurchaseOrder po = new PurchaseOrder();
        po.setPoCode(generateCode(orderDate));
        po.setSupplierId(supplier.getId());
        po.setVatInvoiceNo(SupplierService.blankToNull(request.vatInvoiceNo()));
        po.setOrderDate(orderDate);
        po.setNotes(SupplierService.blankToNull(request.notes()));
        po.setStatus(PurchaseOrder.STATUS_DRAFT);
        po.setCreatedBy(userId);
        po.setUpdatedBy(userId);

        Set<String> seenLines = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO;
        int lineNo = 0;
        for (PurchaseOrderItemRequest r : request.items()) {
            lineNo++;
            String batchCode = r.batchCode().trim().toUpperCase();
            Medicine medicine = medicineRepository.findById(r.medicineId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.MEDICINE_NOT_FOUND));
            String prefix = "Dòng " + lineNo + " (" + medicine.getName() + "): ";

            if (!medicine.isActive()) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST, prefix + "thuốc đã ngừng kinh doanh");
            }
            if (!seenLines.add(medicine.getId() + "|" + batchCode)) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST, prefix + "số lô " + batchCode + " bị nhập trùng trên phiếu");
            }
            if (!r.expiryDate().isAfter(today)) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST, prefix + "hạn sử dụng phải sau ngày hôm nay");
            }
            if (r.manufactureDate() != null && r.manufactureDate().isAfter(today)) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST, prefix + "ngày sản xuất không được ở tương lai");
            }
            if (r.manufactureDate() != null && !r.manufactureDate().isBefore(r.expiryDate())) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST, prefix + "ngày sản xuất phải trước hạn sử dụng");
            }
            batchRepository.findByMedicineIdAndBatchCode(medicine.getId(), batchCode).ifPresent(existing -> {
                if (!existing.getExpiryDate().equals(r.expiryDate())) {
                    throw new BusinessException(ErrorCode.CONFLICT, prefix + "số lô " + batchCode
                            + " đã có trong kho với hạn dùng " + existing.getExpiryDate());
                }
            });

            PurchaseOrderItem item = new PurchaseOrderItem();
            item.setMedicineId(medicine.getId());
            item.setBatchCode(batchCode);
            item.setManufactureDate(r.manufactureDate());
            item.setExpiryDate(r.expiryDate());
            item.setQuantity(r.quantity());
            item.setImportPrice(r.importPrice().setScale(2, RoundingMode.HALF_UP));
            item.setSalePrice(r.salePrice() != null ? r.salePrice().setScale(2, RoundingMode.HALF_UP) : null);
            BigDecimal lineTotal = item.getImportPrice().multiply(BigDecimal.valueOf(r.quantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            item.setLineTotal(lineTotal);
            total = total.add(lineTotal);
            po.addItem(item);
        }
        po.setTotalAmount(total);
        po = purchaseOrderRepository.save(po);

        log.info("Lập phiếu nhập kho [{}] - {} dòng, tổng {}", po.getPoCode(), po.getItems().size(), total);
        return mapper.toPurchaseOrder(po, true);
    }

    /**
     * Hoàn tất nhập kho: tạo/cộng dồn các lô, ghi thẻ kho IMPORT, tăng tồn thuốc. Toàn bộ trong một transaction.
     */
    @Transactional
    public PurchaseOrderResponse receive(String id, String userId) {
        PurchaseOrder po = purchaseOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy phiếu nhập kho"));
        ensureDraft(po);

        // Sắp xếp theo medicine_id để luôn khóa các dòng thuốc theo cùng một thứ tự (tránh deadlock)
        List<PurchaseOrderItem> items = new ArrayList<>(po.getItems());
        items.sort(Comparator.comparing(PurchaseOrderItem::getMedicineId).thenComparing(PurchaseOrderItem::getBatchCode));
        for (PurchaseOrderItem item : items) {
            stockService.receiveBatch(new StockService.ReceiveBatchCommand(
                    item.getMedicineId(), item.getBatchCode(), item.getManufactureDate(), item.getExpiryDate(),
                    item.getImportPrice(), item.getSalePrice(), item.getQuantity(),
                    po.getSupplierId(), po.getId(), userId));
        }

        po.setStatus(PurchaseOrder.STATUS_RECEIVED);
        po.setReceivedAt(Instant.now());
        po.setReceivedBy(userId);
        po.setUpdatedBy(userId);
        po = purchaseOrderRepository.save(po);

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("poCode", po.getPoCode());
        newValues.put("status", po.getStatus());
        newValues.put("itemCount", items.size());
        newValues.put("totalAmount", po.getTotalAmount());
        auditService.record("PO_RECEIVE", "purchase_orders", po.getId(),
                Map.of("status", PurchaseOrder.STATUS_DRAFT), newValues);

        log.info("Hoàn tất nhập kho phiếu [{}]", po.getPoCode());
        return mapper.toPurchaseOrder(po, true);
    }

    @Transactional
    public PurchaseOrderResponse cancel(String id, String reason, String userId) {
        PurchaseOrder po = purchaseOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy phiếu nhập kho"));
        ensureDraft(po);

        po.setStatus(PurchaseOrder.STATUS_CANCELLED);
        po.setCancelledAt(Instant.now());
        po.setCancelledBy(userId);
        po.setCancellationReason(reason.trim());
        po.setUpdatedBy(userId);
        po = purchaseOrderRepository.save(po);

        auditService.record("PO_CANCEL", "purchase_orders", po.getId(),
                Map.of("status", PurchaseOrder.STATUS_DRAFT),
                Map.of("status", po.getStatus(), "reason", po.getCancellationReason()));
        return mapper.toPurchaseOrder(po, true);
    }

    private void ensureDraft(PurchaseOrder po) {
        if (PurchaseOrder.STATUS_RECEIVED.equals(po.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Phiếu " + po.getPoCode() + " đã được nhập kho trước đó");
        }
        if (PurchaseOrder.STATUS_CANCELLED.equals(po.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Phiếu " + po.getPoCode() + " đã bị hủy");
        }
    }

    private PurchaseOrder find(String id) {
        return purchaseOrderRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy phiếu nhập kho"));
    }

    private String generateCode(LocalDate date) {
        String prefix = "PN-" + date.format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        return codeSequenceService.nextCode(prefix, 3, purchaseOrderRepository::existsByPoCode);
    }
}

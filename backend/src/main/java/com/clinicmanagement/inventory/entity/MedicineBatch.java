package com.clinicmanagement.inventory.entity;

import com.clinicmanagement.common.entity.BaseEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Lô thuốc trong kho. Mọi viên thuốc xuất ra đều truy xuất được về một lô cụ thể (FEFO).
 * Trạng thái: ACTIVE (còn hàng), DEPLETED (đã xuất hết), EXPIRED (đã hủy do hết hạn).
 */
@Entity
@Table(name = "medicine_batches")
public class MedicineBatch extends BaseEntity {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_DEPLETED = "DEPLETED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    @Column(name = "medicine_id", columnDefinition = "CHAR(36)", nullable = false)
    private String medicineId;

    @Column(name = "batch_code", length = 50, nullable = false)
    private String batchCode;

    @Column(name = "supplier_id", columnDefinition = "CHAR(36)")
    private String supplierId;

    @Column(name = "purchase_order_id", columnDefinition = "CHAR(36)")
    private String purchaseOrderId;

    @Column(name = "manufacture_date")
    private LocalDate manufactureDate;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "import_price", precision = 15, scale = 2, nullable = false)
    private BigDecimal importPrice = BigDecimal.ZERO;

    @Column(name = "sale_price", precision = 15, scale = 2)
    private BigDecimal salePrice;

    @Column(name = "initial_quantity", nullable = false)
    private int initialQuantity;

    @Column(name = "current_quantity", nullable = false)
    private int currentQuantity;

    @Column(name = "status", length = 20, nullable = false)
    private String status = STATUS_ACTIVE;

    // Để null khi tạo mới: Spring Data dựa vào version == null để nhận biết entity mới (persist thay vì merge)
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public boolean isExpired(LocalDate today) {
        return expiryDate != null && expiryDate.isBefore(today);
    }

    /** Lô dùng được cho FEFO: đang ACTIVE, còn hàng và chưa quá hạn. */
    public boolean isUsable(LocalDate today) {
        return STATUS_ACTIVE.equals(status) && currentQuantity > 0 && !isExpired(today);
    }

    public String getMedicineId() { return medicineId; }
    public void setMedicineId(String medicineId) { this.medicineId = medicineId; }

    public String getBatchCode() { return batchCode; }
    public void setBatchCode(String batchCode) { this.batchCode = batchCode; }

    public String getSupplierId() { return supplierId; }
    public void setSupplierId(String supplierId) { this.supplierId = supplierId; }

    public String getPurchaseOrderId() { return purchaseOrderId; }
    public void setPurchaseOrderId(String purchaseOrderId) { this.purchaseOrderId = purchaseOrderId; }

    public LocalDate getManufactureDate() { return manufactureDate; }
    public void setManufactureDate(LocalDate manufactureDate) { this.manufactureDate = manufactureDate; }

    public LocalDate getExpiryDate() { return expiryDate; }
    public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }

    public BigDecimal getImportPrice() { return importPrice; }
    public void setImportPrice(BigDecimal importPrice) { this.importPrice = importPrice; }

    public BigDecimal getSalePrice() { return salePrice; }
    public void setSalePrice(BigDecimal salePrice) { this.salePrice = salePrice; }

    public int getInitialQuantity() { return initialQuantity; }
    public void setInitialQuantity(int initialQuantity) { this.initialQuantity = initialQuantity; }

    public int getCurrentQuantity() { return currentQuantity; }
    public void setCurrentQuantity(int currentQuantity) { this.currentQuantity = currentQuantity; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}

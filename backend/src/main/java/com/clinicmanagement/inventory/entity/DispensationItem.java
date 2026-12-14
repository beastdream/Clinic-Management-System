package com.clinicmanagement.inventory.entity;

import com.clinicmanagement.common.entity.BaseEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Một dòng xuất kho của phiếu cấp phát: thuốc X, lấy từ lô Y (hạn dùng Z), số lượng N.
 * Một dòng thuốc trên đơn có thể tách thành nhiều dòng cấp phát nếu phải lấy từ nhiều lô (FEFO).
 */
@Entity
@Table(name = "dispensation_items")
public class DispensationItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispensation_id", nullable = false)
    private Dispensation dispensation;

    @Column(name = "prescription_item_id", columnDefinition = "CHAR(36)", nullable = false)
    private String prescriptionItemId;

    @Column(name = "medicine_id", columnDefinition = "CHAR(36)", nullable = false)
    private String medicineId;

    @Column(name = "medicine_name", length = 150, nullable = false)
    private String medicineName;

    @Column(name = "unit", length = 30, nullable = false)
    private String unit;

    @Column(name = "batch_id", columnDefinition = "CHAR(36)", nullable = false)
    private String batchId;

    @Column(name = "batch_code", length = 50, nullable = false)
    private String batchCode;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "unit_price", precision = 15, scale = 2, nullable = false)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "amount", precision = 15, scale = 2, nullable = false)
    private BigDecimal amount = BigDecimal.ZERO;

    public Dispensation getDispensation() { return dispensation; }
    public void setDispensation(Dispensation dispensation) { this.dispensation = dispensation; }

    public String getPrescriptionItemId() { return prescriptionItemId; }
    public void setPrescriptionItemId(String prescriptionItemId) { this.prescriptionItemId = prescriptionItemId; }

    public String getMedicineId() { return medicineId; }
    public void setMedicineId(String medicineId) { this.medicineId = medicineId; }

    public String getMedicineName() { return medicineName; }
    public void setMedicineName(String medicineName) { this.medicineName = medicineName; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }

    public String getBatchCode() { return batchCode; }
    public void setBatchCode(String batchCode) { this.batchCode = batchCode; }

    public LocalDate getExpiryDate() { return expiryDate; }
    public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }

    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }

    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
}

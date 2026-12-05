package com.clinicmanagement.inventory.entity;

import com.clinicmanagement.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Thẻ kho: mỗi biến động tồn của một lô sinh ra đúng một bản ghi. Chỉ ghi thêm, không sửa/xóa.
 */
@Entity
@Table(name = "inventory_transactions")
public class InventoryTransaction extends BaseEntity {

    public static final String TYPE_OPENING_BALANCE = "OPENING_BALANCE";
    public static final String TYPE_IMPORT = "IMPORT";
    public static final String TYPE_DISPENSE = "DISPENSE";
    public static final String TYPE_ADJUST_IN = "ADJUST_IN";
    public static final String TYPE_ADJUST_OUT = "ADJUST_OUT";
    public static final String TYPE_EXPIRE_WRITE_OFF = "EXPIRE_WRITE_OFF";

    public static final String REF_PURCHASE_ORDER = "PURCHASE_ORDER";
    public static final String REF_PRESCRIPTION = "PRESCRIPTION";
    public static final String REF_ADJUSTMENT = "ADJUSTMENT";

    @Column(name = "medicine_id", columnDefinition = "CHAR(36)", nullable = false)
    private String medicineId;

    @Column(name = "batch_id", columnDefinition = "CHAR(36)", nullable = false)
    private String batchId;

    @Column(name = "transaction_type", length = 30, nullable = false)
    private String transactionType;

    /** Dương: nhập vào lô, Âm: xuất khỏi lô. */
    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "balance_after", nullable = false)
    private int balanceAfter;

    @Column(name = "reference_type", length = 30)
    private String referenceType;

    @Column(name = "reference_id", columnDefinition = "CHAR(36)")
    private String referenceId;

    @Column(name = "reason", length = 255)
    private String reason;

    @Column(name = "performed_by", columnDefinition = "CHAR(36)")
    private String performedBy;

    public String getMedicineId() { return medicineId; }
    public void setMedicineId(String medicineId) { this.medicineId = medicineId; }

    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }

    public String getTransactionType() { return transactionType; }
    public void setTransactionType(String transactionType) { this.transactionType = transactionType; }

    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }

    public int getBalanceAfter() { return balanceAfter; }
    public void setBalanceAfter(int balanceAfter) { this.balanceAfter = balanceAfter; }

    public String getReferenceType() { return referenceType; }
    public void setReferenceType(String referenceType) { this.referenceType = referenceType; }

    public String getReferenceId() { return referenceId; }
    public void setReferenceId(String referenceId) { this.referenceId = referenceId; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getPerformedBy() { return performedBy; }
    public void setPerformedBy(String performedBy) { this.performedBy = performedBy; }
}

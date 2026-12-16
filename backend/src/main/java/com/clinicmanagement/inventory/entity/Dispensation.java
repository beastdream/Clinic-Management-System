package com.clinicmanagement.inventory.entity;

import com.clinicmanagement.common.entity.BaseEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Phiếu cấp phát thuốc theo đơn. Mỗi đơn thuốc chỉ có tối đa 1 phiếu (ràng buộc UNIQUE prescription_id).
 * Là chứng từ kho: chỉ thêm mới, không sửa, không xóa.
 */
@Entity
@Table(name = "dispensations")
public class Dispensation extends BaseEntity {

    @Column(name = "dispense_code", length = 30, nullable = false, unique = true)
    private String dispenseCode;

    @Column(name = "prescription_id", columnDefinition = "CHAR(36)", nullable = false, unique = true)
    private String prescriptionId;

    @Column(name = "encounter_id", columnDefinition = "CHAR(36)", nullable = false)
    private String encounterId;

    @Column(name = "patient_id", columnDefinition = "CHAR(36)", nullable = false)
    private String patientId;

    @Column(name = "total_amount", precision = 15, scale = 2, nullable = false)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "allergy_warning_acknowledged", nullable = false)
    private boolean allergyWarningAcknowledged;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "dispensed_at", nullable = false)
    private Instant dispensedAt;

    @Column(name = "dispensed_by", columnDefinition = "CHAR(36)")
    private String dispensedBy;

    @Column(name = "created_by", columnDefinition = "CHAR(36)")
    private String createdBy;

    @Column(name = "updated_by", columnDefinition = "CHAR(36)")
    private String updatedBy;

    @OneToMany(mappedBy = "dispensation", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<DispensationItem> items = new ArrayList<>();

    public void addItem(DispensationItem item) {
        items.add(item);
        item.setDispensation(this);
    }

    public String getDispenseCode() { return dispenseCode; }
    public void setDispenseCode(String dispenseCode) { this.dispenseCode = dispenseCode; }

    public String getPrescriptionId() { return prescriptionId; }
    public void setPrescriptionId(String prescriptionId) { this.prescriptionId = prescriptionId; }

    public String getEncounterId() { return encounterId; }
    public void setEncounterId(String encounterId) { this.encounterId = encounterId; }

    public String getPatientId() { return patientId; }
    public void setPatientId(String patientId) { this.patientId = patientId; }

    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }

    public boolean isAllergyWarningAcknowledged() { return allergyWarningAcknowledged; }
    public void setAllergyWarningAcknowledged(boolean allergyWarningAcknowledged) { this.allergyWarningAcknowledged = allergyWarningAcknowledged; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public Instant getDispensedAt() { return dispensedAt; }
    public void setDispensedAt(Instant dispensedAt) { this.dispensedAt = dispensedAt; }

    public String getDispensedBy() { return dispensedBy; }
    public void setDispensedBy(String dispensedBy) { this.dispensedBy = dispensedBy; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }

    public List<DispensationItem> getItems() { return items; }
}

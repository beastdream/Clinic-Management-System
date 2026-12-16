-- =============================================================================
-- V13: CẤP PHÁT THUỐC THEO ĐƠN (PHARMACY DISPENSING)
-- Mỗi đơn thuốc chỉ được cấp phát đúng 1 lần (UNIQUE prescription_id).
-- Mỗi dòng cấp phát ghi rõ lô xuất (batch_id, số lô, hạn dùng) để truy xuất nguồn gốc theo FEFO.
-- Không xóa vật lý: phiếu cấp phát là chứng từ kho, chỉ được thêm mới.
-- =============================================================================

-- 1. Bảng DISPENSATIONS (Phiếu cấp phát thuốc theo đơn)
CREATE TABLE IF NOT EXISTS dispensations (
    id CHAR(36) NOT NULL,
    dispense_code VARCHAR(30) NOT NULL,
    prescription_id CHAR(36) NOT NULL,
    encounter_id CHAR(36) NOT NULL,
    patient_id CHAR(36) NOT NULL,
    total_amount DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    allergy_warning_acknowledged BOOLEAN NOT NULL DEFAULT FALSE,
    notes VARCHAR(500) NULL,
    dispensed_at DATETIME NOT NULL,
    dispensed_by CHAR(36) NULL,
    created_by CHAR(36) NULL,
    updated_by CHAR(36) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_dispensations PRIMARY KEY (id),
    CONSTRAINT uk_dispensations_code UNIQUE (dispense_code),
    CONSTRAINT uk_dispensations_prescription UNIQUE (prescription_id),
    CONSTRAINT fk_disp_prescription FOREIGN KEY (prescription_id) REFERENCES prescriptions (id) ON DELETE RESTRICT,
    CONSTRAINT fk_disp_patient FOREIGN KEY (patient_id) REFERENCES patients (id) ON DELETE RESTRICT,
    INDEX idx_disp_patient (patient_id),
    INDEX idx_disp_dispensed_at (dispensed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Bảng DISPENSATION_ITEMS (Chi tiết xuất theo từng lô)
CREATE TABLE IF NOT EXISTS dispensation_items (
    id CHAR(36) NOT NULL,
    dispensation_id CHAR(36) NOT NULL,
    prescription_item_id CHAR(36) NOT NULL,
    medicine_id CHAR(36) NOT NULL,
    medicine_name VARCHAR(150) NOT NULL,
    unit VARCHAR(30) NOT NULL,
    batch_id CHAR(36) NOT NULL,
    batch_code VARCHAR(50) NOT NULL,
    expiry_date DATE NOT NULL,
    quantity INT NOT NULL,
    unit_price DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    amount DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_dispensation_items PRIMARY KEY (id),
    CONSTRAINT fk_dispitem_dispensation FOREIGN KEY (dispensation_id) REFERENCES dispensations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_dispitem_medicine FOREIGN KEY (medicine_id) REFERENCES medicines (id) ON DELETE RESTRICT,
    CONSTRAINT fk_dispitem_batch FOREIGN KEY (batch_id) REFERENCES medicine_batches (id) ON DELETE RESTRICT,
    CONSTRAINT chk_dispitem_quantity CHECK (quantity > 0),
    INDEX idx_dispitem_dispensation (dispensation_id),
    INDEX idx_dispitem_batch (batch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

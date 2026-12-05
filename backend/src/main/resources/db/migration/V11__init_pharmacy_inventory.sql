-- =============================================================================
-- V11: PHÂN HỆ DƯỢC & KHO THUỐC (PHARMACY INVENTORY)
-- Nhà cung cấp, Phiếu nhập kho theo Lô/Hạn dùng, Lô thuốc, Thẻ kho (giao dịch kho)
-- Quy tắc: số lượng thuốc dùng INT (viên/vỉ/hộp/lọ/gói/ống), tiền dùng DECIMAL(15,2)
-- Không xóa vật lý: nhà cung cấp ngừng hoạt động (is_active), phiếu nhập chuyển CANCELLED
-- =============================================================================

-- 1. Bảng SUPPLIERS (Nhà cung cấp dược phẩm)
CREATE TABLE IF NOT EXISTS suppliers (
    id CHAR(36) NOT NULL,
    code VARCHAR(30) NOT NULL,
    name VARCHAR(150) NOT NULL,
    tax_code VARCHAR(20) NULL,
    phone VARCHAR(20) NULL,
    email VARCHAR(100) NULL,
    address VARCHAR(255) NULL,
    contact_person VARCHAR(100) NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by CHAR(36) NULL,
    updated_by CHAR(36) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_suppliers PRIMARY KEY (id),
    CONSTRAINT uk_suppliers_code UNIQUE (code),
    INDEX idx_suppliers_name (name),
    INDEX idx_suppliers_active (is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Bảng PURCHASE_ORDERS (Phiếu nhập kho dược phẩm)
CREATE TABLE IF NOT EXISTS purchase_orders (
    id CHAR(36) NOT NULL,
    po_code VARCHAR(30) NOT NULL,
    supplier_id CHAR(36) NOT NULL,
    vat_invoice_no VARCHAR(50) NULL,
    order_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT', -- DRAFT, RECEIVED, CANCELLED
    total_amount DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    notes TEXT NULL,
    received_at DATETIME NULL,
    received_by CHAR(36) NULL,
    cancelled_at DATETIME NULL,
    cancelled_by CHAR(36) NULL,
    cancellation_reason VARCHAR(255) NULL,
    created_by CHAR(36) NULL,
    updated_by CHAR(36) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_purchase_orders PRIMARY KEY (id),
    CONSTRAINT uk_purchase_orders_code UNIQUE (po_code),
    CONSTRAINT fk_po_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers (id) ON DELETE RESTRICT,
    INDEX idx_po_status (status),
    INDEX idx_po_supplier (supplier_id),
    INDEX idx_po_order_date (order_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Bảng PURCHASE_ORDER_ITEMS (Chi tiết từng dòng thuốc nhập theo lô)
CREATE TABLE IF NOT EXISTS purchase_order_items (
    id CHAR(36) NOT NULL,
    purchase_order_id CHAR(36) NOT NULL,
    medicine_id CHAR(36) NOT NULL,
    batch_code VARCHAR(50) NOT NULL,
    manufacture_date DATE NULL,
    expiry_date DATE NOT NULL,
    quantity INT NOT NULL,
    import_price DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    sale_price DECIMAL(15,2) NULL,
    line_total DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_purchase_order_items PRIMARY KEY (id),
    CONSTRAINT fk_poi_po FOREIGN KEY (purchase_order_id) REFERENCES purchase_orders (id) ON DELETE RESTRICT,
    CONSTRAINT fk_poi_medicine FOREIGN KEY (medicine_id) REFERENCES medicines (id) ON DELETE RESTRICT,
    CONSTRAINT chk_poi_quantity CHECK (quantity > 0),
    INDEX idx_poi_po (purchase_order_id),
    INDEX idx_poi_medicine (medicine_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Bảng MEDICINE_BATCHES (Lô thuốc - truy xuất nguồn gốc & FEFO)
CREATE TABLE IF NOT EXISTS medicine_batches (
    id CHAR(36) NOT NULL,
    medicine_id CHAR(36) NOT NULL,
    batch_code VARCHAR(50) NOT NULL,
    supplier_id CHAR(36) NULL,
    purchase_order_id CHAR(36) NULL,
    manufacture_date DATE NULL,
    expiry_date DATE NOT NULL,
    import_price DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    sale_price DECIMAL(15,2) NULL,
    initial_quantity INT NOT NULL DEFAULT 0,
    current_quantity INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', -- ACTIVE, DEPLETED, EXPIRED (đã hủy do hết hạn)
    version BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_medicine_batches PRIMARY KEY (id),
    CONSTRAINT uk_batches_medicine_code UNIQUE (medicine_id, batch_code),
    CONSTRAINT fk_batches_medicine FOREIGN KEY (medicine_id) REFERENCES medicines (id) ON DELETE RESTRICT,
    CONSTRAINT fk_batches_supplier FOREIGN KEY (supplier_id) REFERENCES suppliers (id) ON DELETE RESTRICT,
    CONSTRAINT fk_batches_po FOREIGN KEY (purchase_order_id) REFERENCES purchase_orders (id) ON DELETE RESTRICT,
    CONSTRAINT chk_batches_qty CHECK (current_quantity >= 0 AND initial_quantity >= 0),
    INDEX idx_batches_fefo (medicine_id, status, expiry_date),
    INDEX idx_batches_expiry (expiry_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Bảng INVENTORY_TRANSACTIONS (Thẻ kho - nhật ký mọi biến động tồn kho, không sửa/xóa)
CREATE TABLE IF NOT EXISTS inventory_transactions (
    id CHAR(36) NOT NULL,
    medicine_id CHAR(36) NOT NULL,
    batch_id CHAR(36) NOT NULL,
    transaction_type VARCHAR(30) NOT NULL, -- OPENING_BALANCE, IMPORT, DISPENSE, ADJUST_IN, ADJUST_OUT, EXPIRE_WRITE_OFF
    quantity INT NOT NULL,                 -- Dương: nhập, Âm: xuất
    balance_after INT NOT NULL,            -- Tồn của lô sau giao dịch
    reference_type VARCHAR(30) NULL,       -- PURCHASE_ORDER, PRESCRIPTION, ADJUSTMENT
    reference_id CHAR(36) NULL,
    reason VARCHAR(255) NULL,
    performed_by CHAR(36) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_inventory_transactions PRIMARY KEY (id),
    CONSTRAINT fk_invtx_medicine FOREIGN KEY (medicine_id) REFERENCES medicines (id) ON DELETE RESTRICT,
    CONSTRAINT fk_invtx_batch FOREIGN KEY (batch_id) REFERENCES medicine_batches (id) ON DELETE RESTRICT,
    INDEX idx_invtx_medicine_time (medicine_id, created_at),
    INDEX idx_invtx_batch (batch_id),
    INDEX idx_invtx_type_time (transaction_type, created_at),
    INDEX idx_invtx_reference (reference_type, reference_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- DỮ LIỆU GIẢ LẬP (SYNTHETIC DATA) - KHÔNG PHẢI DỮ LIỆU THẬT
-- =============================================================================

-- 6. Nhà cung cấp mẫu
INSERT INTO suppliers (id, code, name, tax_code, phone, email, address, contact_person, is_active, created_at, updated_at) VALUES
('00000000-0000-0000-0040-000000000001', 'NCC-001', 'Công ty CP Dược phẩm Mẫu Số 1', '0100000001', '02430000001', 'kinhdoanh@duocmau1.example', 'Số 1 Đường Mẫu, Hà Nội', 'Nguyễn Văn Mẫu', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('00000000-0000-0000-0040-000000000002', 'NCC-002', 'Công ty TNHH Phân phối Thuốc Mẫu Số 2', '0100000002', '02830000002', 'banhang@duocmau2.example', 'Số 2 Đường Mẫu, TP. Hồ Chí Minh', 'Trần Thị Mẫu', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
('00000000-0000-0000-0040-000000000003', 'NCC-003', 'Công ty CP Thiết bị & Vật tư Y tế Mẫu Số 3', '0100000003', '02360000003', 'lienhe@vattumau3.example', 'Số 3 Đường Mẫu, Đà Nẵng', 'Lê Văn Mẫu', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- 7. Tách tồn kho hiện có của từng thuốc thành 2 lô (khớp đúng current_stock):
--    Lô cũ (~30% tồn): một nửa số thuốc có hạn dùng còn 60 ngày (để demo cảnh báo cận hạn), nửa còn lại 200 ngày
--    Lô mới (phần còn lại): hạn dùng còn 540 ngày
INSERT IGNORE INTO medicine_batches (id, medicine_id, batch_code, supplier_id, manufacture_date, expiry_date,
                                     import_price, sale_price, initial_quantity, current_quantity, status, version, created_at, updated_at)
SELECT UUID(), m.id, CONCAT('LO-', RIGHT(m.id, 4), '-A'), '00000000-0000-0000-0040-000000000001',
       DATE_SUB(CURDATE(), INTERVAL 300 DAY),
       IF(MOD(CONV(RIGHT(m.id, 1), 16, 10), 2) = 1, DATE_ADD(CURDATE(), INTERVAL 60 DAY), DATE_ADD(CURDATE(), INTERVAL 200 DAY)),
       ROUND(m.unit_price * 0.7, 2), m.unit_price,
       FLOOR(m.current_stock * 0.3), FLOOR(m.current_stock * 0.3), 'ACTIVE', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM medicines m
WHERE m.current_stock > 0;

INSERT IGNORE INTO medicine_batches (id, medicine_id, batch_code, supplier_id, manufacture_date, expiry_date,
                                     import_price, sale_price, initial_quantity, current_quantity, status, version, created_at, updated_at)
SELECT UUID(), m.id, CONCAT('LO-', RIGHT(m.id, 4), '-B'), '00000000-0000-0000-0040-000000000002',
       DATE_SUB(CURDATE(), INTERVAL 30 DAY), DATE_ADD(CURDATE(), INTERVAL 540 DAY),
       ROUND(m.unit_price * 0.7, 2), m.unit_price,
       FLOOR(m.current_stock) - FLOOR(m.current_stock * 0.3), FLOOR(m.current_stock) - FLOOR(m.current_stock * 0.3),
       'ACTIVE', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM medicines m
WHERE m.current_stock > 0;

-- Lô có số lượng 0 (thuốc tồn quá ít) đánh dấu DEPLETED
UPDATE medicine_batches SET status = 'DEPLETED' WHERE current_quantity = 0;

-- 8. Ghi thẻ kho "Tồn đầu kỳ" cho các lô vừa tách
INSERT INTO inventory_transactions (id, medicine_id, batch_id, transaction_type, quantity, balance_after,
                                    reference_type, reference_id, reason, performed_by, created_at, updated_at)
SELECT UUID(), b.medicine_id, b.id, 'OPENING_BALANCE', b.current_quantity, b.current_quantity,
       NULL, NULL, 'Tồn đầu kỳ khi khởi tạo quản lý kho theo lô', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM medicine_batches b
WHERE b.current_quantity > 0;

-- 9. Đồng bộ tổng tồn của thuốc = tổng tồn các lô
UPDATE medicines m
SET m.current_stock = (SELECT COALESCE(SUM(b.current_quantity), 0) FROM medicine_batches b WHERE b.medicine_id = m.id);

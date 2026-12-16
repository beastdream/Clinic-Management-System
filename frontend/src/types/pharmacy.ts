import { z } from 'zod';

// ==================== ENUM & NHÃN TIẾNG VIỆT ====================

export const MEDICINE_UNITS = ['VIEN', 'VI', 'HOP', 'LO', 'GOI', 'ONG'] as const;
export type MedicineUnit = (typeof MEDICINE_UNITS)[number];

export const UNIT_LABELS: Record<string, string> = {
  VIEN: 'Viên',
  VI: 'Vỉ',
  HOP: 'Hộp',
  LO: 'Lọ',
  GOI: 'Gói',
  ONG: 'Ống',
};

export const unitLabel = (unit?: string | null) => (unit ? UNIT_LABELS[unit] ?? unit : '');

export type BatchStatus = 'ACTIVE' | 'DEPLETED' | 'EXPIRED';
export type ExpiryState = 'EXPIRED' | 'NEAR_EXPIRY' | 'OK';
export type PurchaseOrderStatus = 'DRAFT' | 'RECEIVED' | 'CANCELLED';
export type AdjustmentType = 'ADJUST_IN' | 'ADJUST_OUT' | 'EXPIRE_WRITE_OFF';

export const BATCH_STATUS_LABELS: Record<BatchStatus, string> = {
  ACTIVE: 'Đang lưu kho',
  DEPLETED: 'Đã xuất hết',
  EXPIRED: 'Đã hủy (hết hạn)',
};

export const PO_STATUS_LABELS: Record<PurchaseOrderStatus, string> = {
  DRAFT: 'Chờ nhập kho',
  RECEIVED: 'Đã nhập kho',
  CANCELLED: 'Đã hủy',
};

export const TRANSACTION_TYPE_LABELS: Record<string, string> = {
  OPENING_BALANCE: 'Tồn đầu kỳ',
  IMPORT: 'Nhập kho',
  DISPENSE: 'Cấp phát theo đơn',
  ADJUST_IN: 'Kiểm kê tăng',
  ADJUST_OUT: 'Kiểm kê giảm',
  EXPIRE_WRITE_OFF: 'Hủy lô hết hạn',
};

export const ADJUSTMENT_TYPE_LABELS: Record<AdjustmentType, string> = {
  ADJUST_IN: 'Kiểm kê tăng (thừa so với sổ sách)',
  ADJUST_OUT: 'Kiểm kê giảm (thiếu / hư hỏng / thất thoát)',
  EXPIRE_WRITE_OFF: 'Hủy toàn bộ lô đã hết hạn',
};

// ==================== DTO ====================

export interface Supplier {
  id: string;
  code: string;
  name: string;
  taxCode?: string;
  phone?: string;
  email?: string;
  address?: string;
  contactPerson?: string;
  active: boolean;
  createdAt: string;
}

export interface MedicineStock {
  id: string;
  code: string;
  name: string;
  genericName: string;
  registrationNumber?: string;
  unit: string;
  unitPrice: number;
  totalStock: number;
  usableStock: number;
  expiredStock: number;
  minStockAlert: number;
  lowStock: boolean;
  prescriptionRequired: boolean;
  active: boolean;
  nearestExpiry?: string;
  activeBatchCount: number;
}

export interface MedicineBatch {
  id: string;
  medicineId: string;
  medicineCode?: string;
  medicineName?: string;
  unit?: string;
  batchCode: string;
  supplierId?: string;
  supplierName?: string;
  purchaseOrderId?: string;
  manufactureDate?: string;
  expiryDate: string;
  daysToExpiry: number;
  expiryState: ExpiryState;
  importPrice: number;
  salePrice?: number;
  initialQuantity: number;
  currentQuantity: number;
  status: BatchStatus;
  createdAt: string;
}

export interface MedicineDetail {
  medicine: MedicineStock;
  batches: MedicineBatch[];
}

export interface ExpiryAlerts {
  withinDays: number;
  expiring: MedicineBatch[];
  expired: MedicineBatch[];
}

export interface PurchaseOrderItem {
  id: string;
  medicineId: string;
  medicineCode?: string;
  medicineName?: string;
  unit?: string;
  batchCode: string;
  manufactureDate?: string;
  expiryDate: string;
  quantity: number;
  importPrice: number;
  salePrice?: number;
  lineTotal: number;
}

export interface PurchaseOrder {
  id: string;
  poCode: string;
  supplierId: string;
  supplierName?: string;
  vatInvoiceNo?: string;
  orderDate: string;
  status: PurchaseOrderStatus;
  totalAmount: number;
  notes?: string;
  itemCount: number;
  receivedAt?: string;
  receivedByName?: string;
  cancelledAt?: string;
  cancellationReason?: string;
  createdByName?: string;
  createdAt: string;
  items: PurchaseOrderItem[];
}

export interface InventoryTransaction {
  id: string;
  medicineId: string;
  medicineCode?: string;
  medicineName?: string;
  unit?: string;
  batchId: string;
  batchCode?: string;
  transactionType: string;
  quantity: number;
  balanceAfter: number;
  referenceType?: string;
  referenceId?: string;
  reason?: string;
  performedByName?: string;
  createdAt: string;
}

export interface PharmacyDashboard {
  activeMedicines: number;
  lowStockCount: number;
  expiringSoonBatchCount: number;
  expiredBatchCount: number;
  draftPurchaseOrders: number;
  pendingPrescriptions: number;
  importsToday: number;
  usableStockValue: number;
  expiringSoon: MedicineBatch[];
  lowStock: MedicineStock[];
}

// ==================== CẤP PHÁT THUỐC THEO ĐƠN ====================

export type DispensingStatus = 'ACTIVE' | 'DISPENSED';

export interface FefoAllocationLine {
  batchId: string;
  batchCode: string;
  expiryDate: string;
  quantity: number;
}

export interface DispensingQueueItem {
  prescriptionId: string;
  prescriptionCode: string;
  status: string;
  prescribedAt: string;
  diagnosis?: string;
  patientId: string;
  patientName?: string;
  patientCode?: string;
  doctorName?: string;
  itemCount: number;
  dispenseCode?: string;
  dispensedAt?: string;
}

export interface DispensingLine {
  prescriptionItemId: string;
  medicineId: string;
  medicineName: string;
  unit: string;
  quantity: number;
  morningDose?: string;
  noonDose?: string;
  eveningDose?: string;
  nightDose?: string;
  usageTiming?: string;
  usageRoute?: string;
  daysCount?: number;
  instructions?: string;
  availableQuantity: number;
  sufficient: boolean;
  allocations: FefoAllocationLine[];
  estimatedAmount?: number;
}

export interface DispensedBatchLine {
  medicineId: string;
  medicineName: string;
  unit: string;
  batchCode: string;
  expiryDate: string;
  quantity: number;
  unitPrice: number;
  amount: number;
}

export interface DispensationSummary {
  id: string;
  dispenseCode: string;
  dispensedAt: string;
  dispensedByName?: string;
  totalAmount: number;
  allergyWarningAcknowledged: boolean;
  notes?: string;
  items: DispensedBatchLine[];
}

export interface DispensingDetail {
  prescriptionId: string;
  prescriptionCode: string;
  status: string;
  prescribedAt: string;
  diagnosis?: string;
  advice?: string;
  doctorName?: string;
  patientId: string;
  patientName?: string;
  patientCode?: string;
  patientDateOfBirth?: string;
  patientGender?: string;
  patientAllergies?: string;
  allergyRisk: boolean;
  allergyMessage?: string;
  allergyMatches: string[];
  lines: DispensingLine[];
  estimatedTotal: number;
  canDispense: boolean;
  blockingReason?: string;
  dispensation?: DispensationSummary;
}

// ==================== ZOD SCHEMAS (khớp validation backend) ====================

const codePattern = /^[A-Za-z0-9_-]+$/;
const todayIso = () => new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' });

export const supplierSchema = z.object({
  code: z
    .string()
    .trim()
    .min(1, 'Mã nhà cung cấp không được để trống')
    .max(30, 'Mã nhà cung cấp tối đa 30 ký tự')
    .regex(codePattern, "Mã chỉ gồm chữ không dấu, số, '-' hoặc '_'"),
  name: z.string().trim().min(1, 'Tên nhà cung cấp không được để trống').max(150, 'Tối đa 150 ký tự'),
  taxCode: z
    .string()
    .trim()
    .regex(/^$|^[0-9]{10}(-[0-9]{3})?$/, "Mã số thuế gồm 10 số hoặc 10 số kèm '-xxx'")
    .optional()
    .or(z.literal('')),
  phone: z.string().trim().regex(/^$|^[0-9+ ]{8,20}$/, 'Số điện thoại không hợp lệ').optional().or(z.literal('')),
  email: z.string().trim().email('Email không hợp lệ').max(100).optional().or(z.literal('')),
  address: z.string().trim().max(255, 'Tối đa 255 ký tự').optional().or(z.literal('')),
  contactPerson: z.string().trim().max(100, 'Tối đa 100 ký tự').optional().or(z.literal('')),
});
export type SupplierFormValues = z.infer<typeof supplierSchema>;

export const medicineSchema = z.object({
  code: z
    .string()
    .trim()
    .min(1, 'Mã thuốc không được để trống')
    .max(30, 'Mã thuốc tối đa 30 ký tự')
    .regex(codePattern, "Mã chỉ gồm chữ không dấu, số, '-' hoặc '_'"),
  name: z.string().trim().min(1, 'Tên biệt dược không được để trống').max(150, 'Tối đa 150 ký tự'),
  genericName: z.string().trim().min(1, 'Tên hoạt chất không được để trống').max(150, 'Tối đa 150 ký tự'),
  registrationNumber: z.string().trim().max(50, 'Tối đa 50 ký tự').optional().or(z.literal('')),
  unit: z.enum(MEDICINE_UNITS, { errorMap: () => ({ message: 'Vui lòng chọn đơn vị tính' }) }),
  unitPrice: z.coerce
    .number({ invalid_type_error: 'Giá bán phải là số' })
    .min(0, 'Giá bán không được âm')
    .max(9_999_999_999, 'Giá bán quá lớn'),
  minStockAlert: z.coerce
    .number({ invalid_type_error: 'Mức tồn tối thiểu phải là số' })
    .int('Mức tồn tối thiểu phải là số nguyên')
    .min(0, 'Không được âm')
    .max(1_000_000, 'Quá lớn'),
  prescriptionRequired: z.boolean(),
});
export type MedicineFormValues = z.infer<typeof medicineSchema>;

export const purchaseOrderItemSchema = z
  .object({
    medicineId: z.string().min(1, 'Chọn thuốc'),
    batchCode: z
      .string()
      .trim()
      .min(1, 'Nhập số lô')
      .max(50, 'Tối đa 50 ký tự')
      .regex(/^[A-Za-z0-9./_-]+$/, 'Số lô không hợp lệ'),
    manufactureDate: z.string().optional().or(z.literal('')),
    expiryDate: z.string().min(1, 'Nhập hạn dùng'),
    quantity: z.coerce
      .number({ invalid_type_error: 'Nhập số lượng' })
      .int('Số lượng phải là số nguyên')
      .min(1, 'Số lượng > 0')
      .max(1_000_000, 'Quá lớn'),
    importPrice: z.coerce.number({ invalid_type_error: 'Nhập giá nhập' }).min(0, 'Không được âm'),
    // Ô trống -> undefined (form dùng setValueAs), không ép về 0
    salePrice: z.number({ invalid_type_error: 'Giá bán phải là số' }).min(0, 'Không được âm').optional(),
  })
  .superRefine((item, ctx) => {
    if (item.expiryDate && item.expiryDate <= todayIso()) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['expiryDate'], message: 'Hạn dùng phải sau hôm nay' });
    }
    if (item.manufactureDate) {
      if (item.manufactureDate > todayIso()) {
        ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['manufactureDate'], message: 'NSX không ở tương lai' });
      } else if (item.expiryDate && item.manufactureDate >= item.expiryDate) {
        ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['manufactureDate'], message: 'NSX phải trước HSD' });
      }
    }
  });

export const purchaseOrderSchema = z
  .object({
    supplierId: z.string().min(1, 'Vui lòng chọn nhà cung cấp'),
    vatInvoiceNo: z.string().trim().max(50, 'Tối đa 50 ký tự').optional().or(z.literal('')),
    orderDate: z.string().optional().or(z.literal('')),
    notes: z.string().trim().max(1000, 'Tối đa 1000 ký tự').optional().or(z.literal('')),
    items: z.array(purchaseOrderItemSchema).min(1, 'Phiếu nhập phải có ít nhất 1 dòng thuốc').max(100),
  })
  .superRefine((po, ctx) => {
    if (po.orderDate && po.orderDate > todayIso()) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['orderDate'], message: 'Ngày nhập không được ở tương lai' });
    }
    const seen = new Set<string>();
    po.items.forEach((item, index) => {
      const key = `${item.medicineId}|${item.batchCode.trim().toUpperCase()}`;
      if (item.medicineId && item.batchCode && seen.has(key)) {
        ctx.addIssue({
          code: z.ZodIssueCode.custom,
          path: ['items', index, 'batchCode'],
          message: 'Số lô bị trùng trên phiếu',
        });
      }
      seen.add(key);
    });
  });
export type PurchaseOrderFormValues = z.infer<typeof purchaseOrderSchema>;

export const reasonSchema = z.object({
  reason: z.string().trim().min(5, 'Lý do tối thiểu 5 ký tự').max(255, 'Tối đa 255 ký tự'),
});
export type ReasonFormValues = z.infer<typeof reasonSchema>;

export const adjustmentSchema = z
  .object({
    type: z.enum(['ADJUST_IN', 'ADJUST_OUT', 'EXPIRE_WRITE_OFF']),
    quantity: z.coerce.number().int('Số lượng phải là số nguyên').optional(),
    reason: z.string().trim().min(10, 'Lý do tối thiểu 10 ký tự').max(255, 'Tối đa 255 ký tự'),
  })
  .superRefine((v, ctx) => {
    if (v.type !== 'EXPIRE_WRITE_OFF' && (!v.quantity || v.quantity < 1)) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['quantity'], message: 'Nhập số lượng lớn hơn 0' });
    }
  });
export type AdjustmentFormValues = z.infer<typeof adjustmentSchema>;

export const dispenseSchema = z.object({
  confirmAllergyWarning: z.boolean(),
  notes: z.string().trim().max(500, 'Ghi chú tối đa 500 ký tự').optional().or(z.literal('')),
});
export type DispenseFormValues = z.infer<typeof dispenseSchema>;

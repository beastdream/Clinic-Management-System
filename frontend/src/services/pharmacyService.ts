import apiClient from '@/lib/axios';
import { ApiResponse, PageResponse } from '@/types/api';
import {
  AdjustmentType,
  DispensingDetail,
  DispensingQueueItem,
  DispensingStatus,
  ExpiryAlerts,
  InventoryTransaction,
  MedicineBatch,
  MedicineDetail,
  MedicineStock,
  PharmacyDashboard,
  PurchaseOrder,
  Supplier,
} from '@/types/pharmacy';

const BASE = '/pharmacy';

/** Bỏ các tham số rỗng để không gửi "?status=" lên backend. */
const clean = (params: Record<string, unknown>) =>
  Object.fromEntries(Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== ''));

export interface PageQuery {
  page?: number;
  size?: number;
}

export interface MedicinePayload {
  code: string;
  name: string;
  genericName: string;
  registrationNumber?: string;
  unit: string;
  unitPrice: number;
  minStockAlert: number;
  prescriptionRequired: boolean;
}

export interface SupplierPayload {
  code: string;
  name: string;
  taxCode?: string;
  phone?: string;
  email?: string;
  address?: string;
  contactPerson?: string;
}

export interface PurchaseOrderPayload {
  supplierId: string;
  vatInvoiceNo?: string;
  orderDate?: string;
  notes?: string;
  items: {
    medicineId: string;
    batchCode: string;
    manufactureDate?: string;
    expiryDate: string;
    quantity: number;
    importPrice: number;
    salePrice?: number;
  }[];
}

export interface AdjustmentPayload {
  batchId: string;
  type: AdjustmentType;
  quantity?: number;
  reason: string;
}

export const pharmacyService = {
  // ---------- Tổng quan ----------
  getDashboard: async () =>
    (await apiClient.get<ApiResponse<PharmacyDashboard>>(`${BASE}/dashboard`)).data,

  // ---------- Danh mục thuốc ----------
  getMedicines: async (params: PageQuery & { search?: string; active?: boolean }) =>
    (await apiClient.get<ApiResponse<PageResponse<MedicineStock>>>(`${BASE}/medicines`, { params: clean({ ...params }) }))
      .data,

  getMedicineDetail: async (id: string) =>
    (await apiClient.get<ApiResponse<MedicineDetail>>(`${BASE}/medicines/${id}`)).data,

  getLowStock: async () => (await apiClient.get<ApiResponse<MedicineStock[]>>(`${BASE}/medicines/low-stock`)).data,

  createMedicine: async (payload: MedicinePayload) =>
    (await apiClient.post<ApiResponse<MedicineStock>>(`${BASE}/medicines`, payload)).data,

  updateMedicine: async (id: string, payload: MedicinePayload) =>
    (await apiClient.put<ApiResponse<MedicineStock>>(`${BASE}/medicines/${id}`, payload)).data,

  setMedicineActive: async (id: string, active: boolean) =>
    (await apiClient.patch<ApiResponse<MedicineStock>>(`${BASE}/medicines/${id}/status`, { active })).data,

  // ---------- Nhà cung cấp ----------
  getSuppliers: async (params: PageQuery & { search?: string; active?: boolean }) =>
    (await apiClient.get<ApiResponse<PageResponse<Supplier>>>(`${BASE}/suppliers`, { params: clean({ ...params }) })).data,

  getActiveSuppliers: async () => (await apiClient.get<ApiResponse<Supplier[]>>(`${BASE}/suppliers/active`)).data,

  createSupplier: async (payload: SupplierPayload) =>
    (await apiClient.post<ApiResponse<Supplier>>(`${BASE}/suppliers`, payload)).data,

  updateSupplier: async (id: string, payload: SupplierPayload) =>
    (await apiClient.put<ApiResponse<Supplier>>(`${BASE}/suppliers/${id}`, payload)).data,

  setSupplierActive: async (id: string, active: boolean) =>
    (await apiClient.patch<ApiResponse<Supplier>>(`${BASE}/suppliers/${id}/status`, { active })).data,

  // ---------- Phiếu nhập kho ----------
  getPurchaseOrders: async (
    params: PageQuery & { status?: string; supplierId?: string; fromDate?: string; toDate?: string; search?: string }
  ) =>
    (
      await apiClient.get<ApiResponse<PageResponse<PurchaseOrder>>>(`${BASE}/purchase-orders`, {
        params: clean({ ...params }),
      })
    ).data,

  getPurchaseOrder: async (id: string) =>
    (await apiClient.get<ApiResponse<PurchaseOrder>>(`${BASE}/purchase-orders/${id}`)).data,

  createPurchaseOrder: async (payload: PurchaseOrderPayload) =>
    (await apiClient.post<ApiResponse<PurchaseOrder>>(`${BASE}/purchase-orders`, payload)).data,

  receivePurchaseOrder: async (id: string) =>
    (await apiClient.post<ApiResponse<PurchaseOrder>>(`${BASE}/purchase-orders/${id}/receive`)).data,

  cancelPurchaseOrder: async (id: string, reason: string) =>
    (await apiClient.post<ApiResponse<PurchaseOrder>>(`${BASE}/purchase-orders/${id}/cancel`, { reason })).data,

  // ---------- Lô thuốc & kho ----------
  getBatches: async (params: PageQuery & { medicineId?: string; status?: string; search?: string }) =>
    (await apiClient.get<ApiResponse<PageResponse<MedicineBatch>>>(`${BASE}/batches`, { params: clean({ ...params }) }))
      .data,

  getExpiryAlerts: async (days = 90) =>
    (await apiClient.get<ApiResponse<ExpiryAlerts>>(`${BASE}/batches/alerts/expiring`, { params: { days } })).data,

  getTransactions: async (params: PageQuery & { medicineId?: string; batchId?: string; type?: string }) =>
    (
      await apiClient.get<ApiResponse<PageResponse<InventoryTransaction>>>(`${BASE}/inventory/transactions`, {
        params: clean({ ...params }),
      })
    ).data,

  adjustStock: async (payload: AdjustmentPayload) =>
    (await apiClient.post<ApiResponse<MedicineBatch>>(`${BASE}/inventory/adjustments`, payload)).data,

  // ---------- Cấp phát thuốc theo đơn ----------
  getDispensingQueue: async (params: PageQuery & { status: DispensingStatus; search?: string }) =>
    (
      await apiClient.get<ApiResponse<PageResponse<DispensingQueueItem>>>(`${BASE}/dispensing/prescriptions`, {
        params: clean({ ...params }),
      })
    ).data,

  getDispensingDetail: async (prescriptionId: string) =>
    (await apiClient.get<ApiResponse<DispensingDetail>>(`${BASE}/dispensing/prescriptions/${prescriptionId}`)).data,

  dispense: async (prescriptionId: string, payload: { confirmAllergyWarning: boolean; notes?: string }) =>
    (
      await apiClient.post<ApiResponse<DispensingDetail>>(
        `${BASE}/dispensing/prescriptions/${prescriptionId}/dispense`,
        payload
      )
    ).data,
};

/** PageResponse của backend trả về `items`; một số chỗ cũ dùng `content`. */
export const pageItems = <T,>(page?: PageResponse<T>): T[] => page?.items ?? page?.content ?? [];

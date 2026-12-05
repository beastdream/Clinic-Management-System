import React, { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useFieldArray, useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Ban, ClipboardList, Eye, PackageCheck, Plus, Trash2 } from 'lucide-react';
import { pharmacyService, pageItems } from '@/services/pharmacyService';
import { getApiErrorMessage } from '@/services/authService';
import { Card } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Alert } from '@/components/ui/Alert';
import { Modal } from '@/components/ui/Modal';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { EmptyState, ErrorState, LoadingRows, PageTitle, Pagination } from '@/components/feedback/PageStates';
import { formatDate, formatDateTime, formatVND } from '@/lib/utils';
import {
  PO_STATUS_LABELS,
  PurchaseOrderFormValues,
  PurchaseOrderStatus,
  purchaseOrderSchema,
  ReasonFormValues,
  reasonSchema,
  unitLabel,
} from '@/types/pharmacy';
import { PurchaseOrderStatusBadge } from './components/PharmacyBadges';
import { useIsPharmacist } from './usePharmacyRole';

export const PurchaseOrdersPage: React.FC = () => {
  const queryClient = useQueryClient();
  const canWrite = useIsPharmacist();
  const [searchParams, setSearchParams] = useSearchParams();
  const [status, setStatus] = useState<PurchaseOrderStatus | ''>('');
  const [page, setPage] = useState(0);
  const [viewingId, setViewingId] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const creating = canWrite && searchParams.get('new') === '1';

  const params = { status, page, size: 15 };
  const query = useQuery({
    queryKey: ['pharmacy', 'purchase-orders', params],
    queryFn: () => pharmacyService.getPurchaseOrders(params),
    placeholderData: keepPreviousData,
  });
  const pageData = query.data?.data;
  const orders = pageItems(pageData);

  const openCreate = () => setSearchParams({ new: '1' });
  const closeCreate = () => setSearchParams({});

  return (
    <div className="space-y-5">
      <PageTitle
        icon={ClipboardList}
        title="Phiếu nhập kho"
        description="Lập phiếu theo hóa đơn nhà cung cấp, ghi rõ số lô và hạn dùng. Tồn kho chỉ tăng khi bấm “Hoàn tất nhập kho”."
        actions={
          canWrite && (
            <Button className="gap-2" onClick={openCreate}>
              <Plus className="h-4 w-4" /> Lập phiếu nhập
            </Button>
          )
        }
      />

      {message && (
        <Alert variant="success" onClick={() => setMessage(null)} className="cursor-pointer">
          {message}
        </Alert>
      )}

      <Card>
        <div className="flex flex-wrap gap-2 border-b border-slate-100 p-4">
          {(['', 'DRAFT', 'RECEIVED', 'CANCELLED'] as const).map((s) => (
            <Button
              key={s || 'all'}
              size="sm"
              variant={status === s ? 'default' : 'outline'}
              onClick={() => {
                setStatus(s);
                setPage(0);
              }}
            >
              {s ? PO_STATUS_LABELS[s] : 'Tất cả'}
            </Button>
          ))}
        </div>

        {query.isLoading ? (
          <LoadingRows />
        ) : query.isError ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        ) : orders.length === 0 ? (
          <EmptyState title="Chưa có phiếu nhập kho" />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Mã phiếu</th>
                  <th className="px-4 py-3">Nhà cung cấp</th>
                  <th className="px-4 py-3">Ngày nhập</th>
                  <th className="px-4 py-3 text-right">Số dòng</th>
                  <th className="px-4 py-3 text-right">Tổng tiền</th>
                  <th className="px-4 py-3">Trạng thái</th>
                  <th className="px-4 py-3 text-right" />
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {orders.map((po) => (
                  <tr key={po.id} className="hover:bg-slate-50/60">
                    <td className="px-4 py-3">
                      <div className="font-mono text-xs font-semibold text-slate-800">{po.poCode}</div>
                      {po.vatInvoiceNo && <div className="text-xs text-slate-500">HĐ VAT: {po.vatInvoiceNo}</div>}
                    </td>
                    <td className="px-4 py-3">{po.supplierName}</td>
                    <td className="px-4 py-3 text-xs">{formatDate(po.orderDate)}</td>
                    <td className="px-4 py-3 text-right">{po.itemCount}</td>
                    <td className="px-4 py-3 text-right font-semibold">{formatVND(po.totalAmount)}</td>
                    <td className="px-4 py-3">
                      <PurchaseOrderStatusBadge status={po.status} />
                    </td>
                    <td className="px-4 py-3 text-right">
                      <Button size="sm" variant="ghost" className="gap-1" onClick={() => setViewingId(po.id)}>
                        <Eye className="h-4 w-4" /> Chi tiết
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {pageData && (
          <Pagination page={page} totalPages={pageData.totalPages} totalElements={pageData.totalElements} onChange={setPage} />
        )}
      </Card>

      {creating && (
        <CreatePurchaseOrderModal
          onClose={closeCreate}
          onCreated={(id, text) => {
            closeCreate();
            setMessage(text);
            setViewingId(id);
            queryClient.invalidateQueries({ queryKey: ['pharmacy'] });
          }}
        />
      )}
      {viewingId && (
        <PurchaseOrderDetailModal
          id={viewingId}
          canWrite={canWrite}
          onClose={() => setViewingId(null)}
          onChanged={(text) => {
            setMessage(text);
            queryClient.invalidateQueries({ queryKey: ['pharmacy'] });
          }}
        />
      )}
    </div>
  );
};

// ==================== Lập phiếu nhập ====================

const emptyItem: PurchaseOrderFormValues['items'][number] = {
  medicineId: '',
  batchCode: '',
  manufactureDate: '',
  expiryDate: '',
  quantity: 1,
  importPrice: 0,
  salePrice: undefined,
};

function CreatePurchaseOrderModal({ onClose, onCreated }: {
  onClose: () => void;
  onCreated: (id: string, message: string) => void;
}) {
  const suppliersQuery = useQuery({ queryKey: ['pharmacy', 'suppliers', 'active'], queryFn: pharmacyService.getActiveSuppliers });
  const medicinesQuery = useQuery({
    queryKey: ['pharmacy', 'medicines', 'select'],
    queryFn: () => pharmacyService.getMedicines({ active: true, page: 0, size: 100 }),
  });
  const suppliers = suppliersQuery.data?.data ?? [];
  const medicines = pageItems(medicinesQuery.data?.data);

  const {
    register,
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<PurchaseOrderFormValues>({
    resolver: zodResolver(purchaseOrderSchema),
    defaultValues: { supplierId: '', vatInvoiceNo: '', orderDate: '', notes: '', items: [{ ...emptyItem }] },
  });
  const { fields, append, remove } = useFieldArray({ control, name: 'items' });
  const items = useWatch({ control, name: 'items' });
  const total = (items ?? []).reduce((sum, i) => sum + (Number(i.quantity) || 0) * (Number(i.importPrice) || 0), 0);

  const mutation = useMutation({
    mutationFn: (v: PurchaseOrderFormValues) =>
      pharmacyService.createPurchaseOrder({
        supplierId: v.supplierId,
        vatInvoiceNo: v.vatInvoiceNo || undefined,
        orderDate: v.orderDate || undefined,
        notes: v.notes || undefined,
        items: v.items.map((i) => ({
          medicineId: i.medicineId,
          batchCode: i.batchCode.trim().toUpperCase(),
          manufactureDate: i.manufactureDate || undefined,
          expiryDate: i.expiryDate,
          quantity: i.quantity,
          importPrice: i.importPrice,
          salePrice: i.salePrice,
        })),
      }),
    onSuccess: (res) => onCreated(res.data.id, res.message),
  });

  const submit = handleSubmit((v) => mutation.mutate(v));
  const cell = (hasError?: boolean) => `${inputClassName(hasError)} h-9 text-xs`;

  return (
    <Modal
      open
      size="xl"
      onClose={onClose}
      title="Lập phiếu nhập kho"
      description="Phiếu được lưu ở trạng thái “Chờ nhập kho”. Kiểm tra hàng thực nhận rồi mới bấm “Hoàn tất nhập kho”."
      footer={
        <>
          <span className="mr-auto self-center text-sm text-slate-600">
            Tổng tiền hàng: <strong className="text-slate-900">{formatVND(total)}</strong>
          </span>
          <Button variant="outline" onClick={onClose}>
            Hủy
          </Button>
          <Button isLoading={mutation.isPending} onClick={submit}>
            Lưu phiếu
          </Button>
        </>
      }
    >
      <form className="space-y-4" onSubmit={submit}>
        {mutation.isError && (
          <Alert variant="destructive">{getApiErrorMessage(mutation.error, 'Không lập được phiếu nhập.')}</Alert>
        )}
        {(suppliersQuery.isError || medicinesQuery.isError) && (
          <Alert variant="destructive">Không tải được danh sách nhà cung cấp hoặc thuốc.</Alert>
        )}
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
          <FormField label="Nhà cung cấp" htmlFor="supplierId" required error={errors.supplierId?.message}>
            <select id="supplierId" {...register('supplierId')} className={inputClassName(!!errors.supplierId)}>
              <option value="">-- Chọn nhà cung cấp --</option>
              {suppliers.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </select>
          </FormField>
          <FormField label="Số hóa đơn VAT" htmlFor="vatInvoiceNo" error={errors.vatInvoiceNo?.message}>
            <input id="vatInvoiceNo" {...register('vatInvoiceNo')} className={inputClassName(!!errors.vatInvoiceNo)} />
          </FormField>
          <FormField label="Ngày nhập" htmlFor="orderDate" error={errors.orderDate?.message} hint="Bỏ trống = hôm nay">
            <input id="orderDate" type="date" {...register('orderDate')} className={inputClassName(!!errors.orderDate)} />
          </FormField>
        </div>

        <div className="overflow-x-auto rounded-lg border border-slate-200">
          <table className="w-full min-w-[900px] text-xs">
            <thead className="bg-slate-50 text-left font-semibold uppercase text-slate-500">
              <tr>
                <th className="px-2 py-2">Thuốc *</th>
                <th className="whitespace-nowrap px-2 py-2">Số lô *</th>
                <th className="px-2 py-2">NSX</th>
                <th className="px-2 py-2">HSD *</th>
                <th className="px-2 py-2">SL *</th>
                <th className="px-2 py-2">Giá nhập *</th>
                <th className="px-2 py-2">Giá bán</th>
                <th className="px-2 py-2" />
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 align-top">
              {fields.map((field, index) => {
                const e = errors.items?.[index];
                return (
                  <tr key={field.id}>
                    <td className="w-64 px-2 py-2">
                      <select {...register(`items.${index}.medicineId`)} className={cell(!!e?.medicineId)}>
                        <option value="">-- Chọn thuốc --</option>
                        {medicines.map((m) => (
                          <option key={m.id} value={m.id}>
                            {m.name} ({unitLabel(m.unit)})
                          </option>
                        ))}
                      </select>
                      <FieldError message={e?.medicineId?.message} />
                    </td>
                    <td className="w-32 min-w-[8rem] px-2 py-2">
                      <input {...register(`items.${index}.batchCode`)} className={cell(!!e?.batchCode)} />
                      <FieldError message={e?.batchCode?.message} />
                    </td>
                    <td className="px-2 py-2">
                      <input type="date" {...register(`items.${index}.manufactureDate`)} className={cell(!!e?.manufactureDate)} />
                      <FieldError message={e?.manufactureDate?.message} />
                    </td>
                    <td className="px-2 py-2">
                      <input type="date" {...register(`items.${index}.expiryDate`)} className={cell(!!e?.expiryDate)} />
                      <FieldError message={e?.expiryDate?.message} />
                    </td>
                    <td className="w-24 px-2 py-2">
                      <input type="number" min={1} {...register(`items.${index}.quantity`)} className={cell(!!e?.quantity)} />
                      <FieldError message={e?.quantity?.message} />
                    </td>
                    <td className="w-28 px-2 py-2">
                      <input type="number" min={0} step={100} {...register(`items.${index}.importPrice`)} className={cell(!!e?.importPrice)} />
                      <FieldError message={e?.importPrice?.message} />
                    </td>
                    <td className="w-28 px-2 py-2">
                      <input
                        type="number"
                        min={0}
                        step={100}
                        {...register(`items.${index}.salePrice`, {
                          setValueAs: (v) => (v === '' || v === null || v === undefined ? undefined : Number(v)),
                        })}
                        className={cell(!!e?.salePrice)}
                      />
                      <FieldError message={e?.salePrice?.message} />
                    </td>
                    <td className="px-2 py-2">
                      <Button
                        type="button"
                        size="icon"
                        variant="ghost"
                        title="Xóa dòng"
                        disabled={fields.length === 1}
                        onClick={() => remove(index)}
                      >
                        <Trash2 className="h-4 w-4 text-rose-500" />
                      </Button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
        {errors.items?.message && <p className="text-xs text-rose-600">{errors.items.message}</p>}
        <Button type="button" variant="outline" size="sm" className="gap-1" onClick={() => append({ ...emptyItem })}>
          <Plus className="h-4 w-4" /> Thêm dòng thuốc
        </Button>

        <FormField label="Ghi chú" htmlFor="notes" error={errors.notes?.message}>
          <textarea id="notes" rows={2} {...register('notes')} className={`${inputClassName(!!errors.notes)} h-auto py-2`} />
        </FormField>
      </form>
    </Modal>
  );
}

function FieldError({ message }: { message?: string }) {
  return message ? <p className="mt-1 text-[11px] text-rose-600">{message}</p> : null;
}

// ==================== Chi tiết phiếu: Hoàn tất nhập kho / Hủy ====================

function PurchaseOrderDetailModal({ id, canWrite, onClose, onChanged }: {
  id: string;
  canWrite: boolean;
  onClose: () => void;
  onChanged: (message: string) => void;
}) {
  const queryClient = useQueryClient();
  const [cancelling, setCancelling] = useState(false);
  const query = useQuery({ queryKey: ['pharmacy', 'purchase-order', id], queryFn: () => pharmacyService.getPurchaseOrder(id) });
  const po = query.data?.data;

  const refresh = (message: string) => {
    queryClient.invalidateQueries({ queryKey: ['pharmacy', 'purchase-order', id] });
    onChanged(message);
  };

  const receiveMutation = useMutation({
    mutationFn: () => pharmacyService.receivePurchaseOrder(id),
    onSuccess: (res) => refresh(res.message),
  });

  const cancelForm = useForm<ReasonFormValues>({ resolver: zodResolver(reasonSchema), defaultValues: { reason: '' } });
  const cancelMutation = useMutation({
    mutationFn: (v: ReasonFormValues) => pharmacyService.cancelPurchaseOrder(id, v.reason),
    onSuccess: (res) => {
      setCancelling(false);
      refresh(res.message);
    },
  });

  const isDraft = po?.status === 'DRAFT';

  return (
    <Modal
      open
      size="xl"
      onClose={onClose}
      title={po ? `Phiếu nhập ${po.poCode}` : 'Chi tiết phiếu nhập'}
      description={po ? `${po.supplierName ?? ''} · Ngày nhập ${formatDate(po.orderDate)}` : undefined}
      footer={
        canWrite && isDraft && !cancelling ? (
          <>
            <Button variant="outline" className="gap-1" onClick={() => setCancelling(true)}>
              <Ban className="h-4 w-4" /> Hủy phiếu
            </Button>
            <Button
              className="gap-1"
              isLoading={receiveMutation.isPending}
              onClick={() => {
                if (window.confirm('Xác nhận đã kiểm đủ hàng và hoàn tất nhập kho? Thao tác này không thể hoàn tác.')) {
                  receiveMutation.mutate();
                }
              }}
            >
              <PackageCheck className="h-4 w-4" /> Hoàn tất nhập kho
            </Button>
          </>
        ) : undefined
      }
    >
      {query.isLoading ? (
        <LoadingRows rows={4} />
      ) : query.isError ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} />
      ) : po ? (
        <div className="space-y-4">
          {receiveMutation.isError && (
            <Alert variant="destructive">{getApiErrorMessage(receiveMutation.error, 'Không hoàn tất được nhập kho.')}</Alert>
          )}
          <div className="flex flex-wrap items-center gap-x-6 gap-y-2 text-sm">
            <PurchaseOrderStatusBadge status={po.status} />
            {po.vatInvoiceNo && <span>HĐ VAT: <strong>{po.vatInvoiceNo}</strong></span>}
            <span>Người lập: <strong>{po.createdByName ?? '—'}</strong></span>
            {po.receivedAt && (
              <span>
                Nhập kho lúc <strong>{formatDateTime(po.receivedAt)}</strong> bởi <strong>{po.receivedByName ?? '—'}</strong>
              </span>
            )}
          </div>
          {po.status === 'CANCELLED' && po.cancellationReason && (
            <Alert variant="warning" title="Phiếu đã hủy">
              {po.cancellationReason}
            </Alert>
          )}
          {po.notes && <p className="rounded-lg bg-slate-50 p-3 text-sm text-slate-600">{po.notes}</p>}

          <div className="overflow-x-auto rounded-lg border border-slate-200">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
                <tr>
                  <th className="px-3 py-2">Thuốc</th>
                  <th className="px-3 py-2">Số lô</th>
                  <th className="px-3 py-2">NSX / HSD</th>
                  <th className="px-3 py-2 text-right">SL</th>
                  <th className="px-3 py-2 text-right">Giá nhập</th>
                  <th className="px-3 py-2 text-right">Thành tiền</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {po.items.map((i) => (
                  <tr key={i.id}>
                    <td className="px-3 py-2">
                      <div className="font-semibold">{i.medicineName}</div>
                      <div className="text-xs text-slate-500">{i.medicineCode}</div>
                    </td>
                    <td className="px-3 py-2 font-mono text-xs">{i.batchCode}</td>
                    <td className="px-3 py-2 text-xs">
                      {i.manufactureDate ? formatDate(i.manufactureDate) : '—'} / {formatDate(i.expiryDate)}
                    </td>
                    <td className="px-3 py-2 text-right">
                      {i.quantity} {unitLabel(i.unit)}
                    </td>
                    <td className="px-3 py-2 text-right">{formatVND(i.importPrice)}</td>
                    <td className="px-3 py-2 text-right font-semibold">{formatVND(i.lineTotal)}</td>
                  </tr>
                ))}
              </tbody>
              <tfoot>
                <tr className="bg-slate-50 font-bold">
                  <td colSpan={5} className="px-3 py-2 text-right">
                    Tổng cộng
                  </td>
                  <td className="px-3 py-2 text-right">{formatVND(po.totalAmount)}</td>
                </tr>
              </tfoot>
            </table>
          </div>

          {cancelling && (
            <form
              className="space-y-3 rounded-lg border border-rose-200 bg-rose-50/50 p-4"
              onSubmit={cancelForm.handleSubmit((v) => cancelMutation.mutate(v))}
            >
              {cancelMutation.isError && (
                <Alert variant="destructive">{getApiErrorMessage(cancelMutation.error, 'Không hủy được phiếu.')}</Alert>
              )}
              <FormField label="Lý do hủy phiếu" htmlFor="reason" required error={cancelForm.formState.errors.reason?.message}>
                <input id="reason" {...cancelForm.register('reason')} className={inputClassName(!!cancelForm.formState.errors.reason)} />
              </FormField>
              <div className="flex justify-end gap-2">
                <Button type="button" variant="outline" size="sm" onClick={() => setCancelling(false)}>
                  Quay lại
                </Button>
                <Button type="submit" variant="destructive" size="sm" isLoading={cancelMutation.isPending}>
                  Xác nhận hủy phiếu
                </Button>
              </div>
            </form>
          )}
        </div>
      ) : null}
    </Modal>
  );
}

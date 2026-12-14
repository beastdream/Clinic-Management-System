import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Eye, Pencil, Pill, Plus, Power, Search } from 'lucide-react';
import { pharmacyService, pageItems } from '@/services/pharmacyService';
import { getApiErrorMessage } from '@/services/authService';
import { Card } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { Alert } from '@/components/ui/Alert';
import { Modal } from '@/components/ui/Modal';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { EmptyState, ErrorState, LoadingRows, PageTitle, Pagination } from '@/components/feedback/PageStates';
import { formatDate, formatVND } from '@/lib/utils';
import { MEDICINE_UNITS, MedicineFormValues, MedicineStock, medicineSchema, unitLabel, UNIT_LABELS } from '@/types/pharmacy';
import { BatchStatusBadge, ExpiryBadge } from './components/PharmacyBadges';
import { useIsPharmacist } from './usePharmacyRole';

export const PharmacyMedicinesPage: React.FC = () => {
  const queryClient = useQueryClient();
  const canWrite = useIsPharmacist();
  const [search, setSearch] = useState('');
  const [debounced, setDebounced] = useState('');
  const [active, setActive] = useState<'all' | 'true' | 'false'>('true');
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState<MedicineStock | 'new' | null>(null);
  const [viewingId, setViewingId] = useState<string | null>(null);
  const [message, setMessage] = useState<{ type: 'success' | 'destructive'; text: string } | null>(null);

  useEffect(() => {
    const t = setTimeout(() => {
      setDebounced(search.trim());
      setPage(0);
    }, 350);
    return () => clearTimeout(t);
  }, [search]);

  const params = { search: debounced, active: active === 'all' ? undefined : active === 'true', page, size: 15 };
  const query = useQuery({
    queryKey: ['pharmacy', 'medicines', params],
    queryFn: () => pharmacyService.getMedicines(params),
    placeholderData: keepPreviousData,
  });
  const pageData = query.data?.data;
  const medicines = pageItems(pageData);

  const toggleMutation = useMutation({
    mutationFn: (m: MedicineStock) => pharmacyService.setMedicineActive(m.id, !m.active),
    onSuccess: (res) => {
      setMessage({ type: 'success', text: res.message });
      queryClient.invalidateQueries({ queryKey: ['pharmacy'] });
    },
    onError: (err) => setMessage({ type: 'destructive', text: getApiErrorMessage(err, 'Không cập nhật được trạng thái thuốc.') }),
  });

  return (
    <div className="space-y-5">
      <PageTitle
        icon={Pill}
        title="Danh mục thuốc"
        description="Biệt dược, hoạt chất, đơn vị tính, giá bán và tồn kho theo lô. Tồn kho chỉ thay đổi qua nhập kho, cấp phát hoặc kiểm kê."
        actions={
          canWrite && (
            <Button className="gap-2" onClick={() => setEditing('new')}>
              <Plus className="h-4 w-4" /> Thêm thuốc
            </Button>
          )
        }
      />

      {message && (
        <Alert variant={message.type} onClick={() => setMessage(null)} className="cursor-pointer">
          {message.text}
        </Alert>
      )}

      <Card>
        <div className="flex flex-col gap-3 border-b border-slate-100 p-4 sm:flex-row">
          <div className="relative flex-1">
            <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Tìm theo mã, tên biệt dược hoặc hoạt chất..."
              className={`${inputClassName()} pl-9`}
            />
          </div>
          <select
            value={active}
            onChange={(e) => {
              setActive(e.target.value as typeof active);
              setPage(0);
            }}
            className={`${inputClassName()} sm:w-56`}
          >
            <option value="true">Đang kinh doanh</option>
            <option value="false">Ngừng kinh doanh</option>
            <option value="all">Tất cả</option>
          </select>
        </div>

        {query.isLoading ? (
          <LoadingRows />
        ) : query.isError ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        ) : medicines.length === 0 ? (
          <EmptyState title="Không tìm thấy thuốc phù hợp" description="Thử từ khóa khác hoặc thay đổi bộ lọc trạng thái." />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Thuốc</th>
                  <th className="px-4 py-3">ĐVT</th>
                  <th className="px-4 py-3 text-right">Giá bán</th>
                  <th className="px-4 py-3 text-right">Tồn dùng được</th>
                  <th className="px-4 py-3">HSD gần nhất</th>
                  <th className="px-4 py-3">Trạng thái</th>
                  <th className="px-4 py-3 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {medicines.map((m) => (
                  <tr key={m.id} className="hover:bg-slate-50/60">
                    <td className="px-4 py-3">
                      <div className="font-semibold text-slate-800">{m.name}</div>
                      <div className="text-xs text-slate-500">
                        {m.code} · {m.genericName}
                        {m.prescriptionRequired && <span className="ml-1 font-semibold text-rose-600">· Kê đơn</span>}
                      </div>
                    </td>
                    <td className="px-4 py-3">{unitLabel(m.unit)}</td>
                    <td className="px-4 py-3 text-right">{formatVND(m.unitPrice)}</td>
                    <td className="px-4 py-3 text-right">
                      <span className={m.lowStock ? 'font-bold text-amber-700' : 'font-semibold text-slate-800'}>
                        {m.usableStock.toLocaleString('vi-VN')}
                      </span>
                      <div className="text-[11px] text-slate-400">tối thiểu {m.minStockAlert}</div>
                      {m.expiredStock > 0 && (
                        <div className="text-[11px] font-semibold text-rose-600">{m.expiredStock} quá hạn chờ hủy</div>
                      )}
                    </td>
                    <td className="px-4 py-3 text-xs">{m.nearestExpiry ? formatDate(m.nearestExpiry) : '—'}</td>
                    <td className="px-4 py-3">
                      {m.active ? <Badge variant="success">Đang kinh doanh</Badge> : <Badge variant="secondary">Ngừng</Badge>}
                      {m.lowStock && m.active && <Badge variant="warning" className="ml-1">Sắp hết</Badge>}
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex justify-end gap-1">
                        <Button size="icon" variant="ghost" title="Xem các lô" onClick={() => setViewingId(m.id)}>
                          <Eye className="h-4 w-4" />
                        </Button>
                        {canWrite && (
                          <>
                            <Button size="icon" variant="ghost" title="Sửa" onClick={() => setEditing(m)}>
                              <Pencil className="h-4 w-4" />
                            </Button>
                            <Button
                              size="icon"
                              variant="ghost"
                              title={m.active ? 'Ngừng kinh doanh' : 'Mở lại kinh doanh'}
                              onClick={() => {
                                if (window.confirm(m.active ? `Ngừng kinh doanh thuốc "${m.name}"?` : `Mở lại kinh doanh thuốc "${m.name}"?`)) {
                                  toggleMutation.mutate(m);
                                }
                              }}
                            >
                              <Power className={m.active ? 'h-4 w-4 text-rose-500' : 'h-4 w-4 text-emerald-600'} />
                            </Button>
                          </>
                        )}
                      </div>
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

      {editing && (
        <MedicineFormModal
          medicine={editing === 'new' ? null : editing}
          onClose={() => setEditing(null)}
          onSaved={(text) => {
            setEditing(null);
            setMessage({ type: 'success', text });
            queryClient.invalidateQueries({ queryKey: ['pharmacy'] });
          }}
        />
      )}
      {viewingId && <MedicineDetailModal medicineId={viewingId} onClose={() => setViewingId(null)} />}
    </div>
  );
};

// ==================== Form thêm / sửa thuốc ====================

function MedicineFormModal({ medicine, onClose, onSaved }: {
  medicine: MedicineStock | null;
  onClose: () => void;
  onSaved: (message: string) => void;
}) {
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<MedicineFormValues>({
    resolver: zodResolver(medicineSchema),
    defaultValues: medicine
      ? {
          code: medicine.code,
          name: medicine.name,
          genericName: medicine.genericName,
          registrationNumber: medicine.registrationNumber ?? '',
          unit: medicine.unit as MedicineFormValues['unit'],
          unitPrice: medicine.unitPrice,
          minStockAlert: medicine.minStockAlert,
          prescriptionRequired: medicine.prescriptionRequired,
        }
      : { code: '', name: '', genericName: '', registrationNumber: '', unit: 'VIEN', unitPrice: 0, minStockAlert: 50, prescriptionRequired: true },
  });

  const mutation = useMutation({
    mutationFn: (values: MedicineFormValues) => {
      const payload = { ...values, registrationNumber: values.registrationNumber || undefined };
      return medicine ? pharmacyService.updateMedicine(medicine.id, payload) : pharmacyService.createMedicine(payload);
    },
    onSuccess: (res) => onSaved(res.message),
  });

  return (
    <Modal
      open
      onClose={onClose}
      title={medicine ? `Sửa thông tin thuốc ${medicine.code}` : 'Thêm thuốc vào danh mục'}
      description="Tồn kho ban đầu bằng 0 - nhập hàng qua chức năng Phiếu nhập kho."
      footer={
        <>
          <Button variant="outline" onClick={onClose}>
            Hủy
          </Button>
          <Button isLoading={mutation.isPending} onClick={handleSubmit((v) => mutation.mutate(v))}>
            Lưu
          </Button>
        </>
      }
    >
      <form className="grid grid-cols-1 gap-4 sm:grid-cols-2" onSubmit={handleSubmit((v) => mutation.mutate(v))}>
        {mutation.isError && (
          <div className="sm:col-span-2">
            <Alert variant="destructive">{getApiErrorMessage(mutation.error, 'Không lưu được thông tin thuốc.')}</Alert>
          </div>
        )}
        <FormField label="Mã thuốc" htmlFor="code" required error={errors.code?.message}>
          <input id="code" {...register('code')} className={inputClassName(!!errors.code)} placeholder="VD: THUOC_PARA_500" />
        </FormField>
        <FormField label="Số đăng ký" htmlFor="registrationNumber" error={errors.registrationNumber?.message}>
          <input id="registrationNumber" {...register('registrationNumber')} className={inputClassName(!!errors.registrationNumber)} placeholder="VD: VD-12345-20" />
        </FormField>
        <div className="sm:col-span-2">
          <FormField label="Tên biệt dược" htmlFor="name" required error={errors.name?.message}>
            <input id="name" {...register('name')} className={inputClassName(!!errors.name)} />
          </FormField>
        </div>
        <div className="sm:col-span-2">
          <FormField label="Hoạt chất" htmlFor="genericName" required error={errors.genericName?.message}>
            <input id="genericName" {...register('genericName')} className={inputClassName(!!errors.genericName)} />
          </FormField>
        </div>
        <FormField label="Đơn vị tính" htmlFor="unit" required error={errors.unit?.message}>
          <select id="unit" {...register('unit')} className={inputClassName(!!errors.unit)}>
            {MEDICINE_UNITS.map((u) => (
              <option key={u} value={u}>
                {UNIT_LABELS[u]}
              </option>
            ))}
          </select>
        </FormField>
        <FormField label="Giá bán (VNĐ / đơn vị)" htmlFor="unitPrice" required error={errors.unitPrice?.message}>
          <input id="unitPrice" type="number" min={0} step={100} {...register('unitPrice')} className={inputClassName(!!errors.unitPrice)} />
        </FormField>
        <FormField label="Mức tồn tối thiểu" htmlFor="minStockAlert" required error={errors.minStockAlert?.message} hint="Cảnh báo khi tồn còn hạn dùng ≤ mức này">
          <input id="minStockAlert" type="number" min={0} {...register('minStockAlert')} className={inputClassName(!!errors.minStockAlert)} />
        </FormField>
        <label className="flex items-center gap-2 self-center text-sm text-slate-700">
          <input type="checkbox" {...register('prescriptionRequired')} className="h-4 w-4 accent-teal-600" />
          Thuốc kê đơn (chỉ bán theo đơn bác sĩ)
        </label>
      </form>
    </Modal>
  );
}

// ==================== Chi tiết thuốc & các lô ====================

function MedicineDetailModal({ medicineId, onClose }: { medicineId: string; onClose: () => void }) {
  const query = useQuery({
    queryKey: ['pharmacy', 'medicine-detail', medicineId],
    queryFn: () => pharmacyService.getMedicineDetail(medicineId),
  });
  const detail = query.data?.data;

  return (
    <Modal
      open
      size="xl"
      onClose={onClose}
      title={detail ? detail.medicine.name : 'Chi tiết thuốc'}
      description={detail ? `${detail.medicine.code} · ${detail.medicine.genericName}` : undefined}
    >
      {query.isLoading ? (
        <LoadingRows rows={4} />
      ) : query.isError ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} />
      ) : detail ? (
        <div className="space-y-4">
          <div className="grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
            <Stat label="Tồn dùng được" value={`${detail.medicine.usableStock} ${unitLabel(detail.medicine.unit)}`} />
            <Stat label="Quá hạn chờ hủy" value={`${detail.medicine.expiredStock} ${unitLabel(detail.medicine.unit)}`} />
            <Stat label="Mức tối thiểu" value={String(detail.medicine.minStockAlert)} />
            <Stat label="Giá bán" value={formatVND(detail.medicine.unitPrice)} />
          </div>
          {detail.batches.length === 0 ? (
            <EmptyState title="Thuốc chưa có lô nào trong kho" />
          ) : (
            <div className="overflow-x-auto rounded-lg border border-slate-200">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
                  <tr>
                    <th className="px-3 py-2">Thứ tự FEFO</th>
                    <th className="px-3 py-2">Số lô</th>
                    <th className="px-3 py-2">NSX</th>
                    <th className="px-3 py-2">HSD</th>
                    <th className="px-3 py-2 text-right">Tồn / Nhập</th>
                    <th className="px-3 py-2">Nhà cung cấp</th>
                    <th className="px-3 py-2">Trạng thái</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {detail.batches.map((b, index) => (
                    <tr key={b.id}>
                      <td className="px-3 py-2 text-xs text-slate-500">#{index + 1}</td>
                      <td className="px-3 py-2 font-mono text-xs font-semibold">{b.batchCode}</td>
                      <td className="px-3 py-2 text-xs">{b.manufactureDate ? formatDate(b.manufactureDate) : '—'}</td>
                      <td className="px-3 py-2 text-xs">
                        <div>{formatDate(b.expiryDate)}</div>
                        {b.status === 'ACTIVE' && b.currentQuantity > 0 && (
                          <ExpiryBadge state={b.expiryState} expiryDate={b.expiryDate} daysToExpiry={b.daysToExpiry} />
                        )}
                      </td>
                      <td className="px-3 py-2 text-right">
                        {b.currentQuantity} / {b.initialQuantity}
                      </td>
                      <td className="px-3 py-2 text-xs">{b.supplierName ?? '—'}</td>
                      <td className="px-3 py-2">
                        <BatchStatusBadge status={b.status} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      ) : null}
    </Modal>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg border border-slate-200 bg-slate-50 p-3">
      <div className="text-xs text-slate-500">{label}</div>
      <div className="mt-1 font-bold text-slate-900">{value}</div>
    </div>
  );
}

import React, { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Boxes, History, Search, SlidersHorizontal, TriangleAlert } from 'lucide-react';
import { pharmacyService, pageItems } from '@/services/pharmacyService';
import { getApiErrorMessage } from '@/services/authService';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Alert } from '@/components/ui/Alert';
import { Modal } from '@/components/ui/Modal';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { EmptyState, ErrorState, LoadingRows, PageTitle, Pagination } from '@/components/feedback/PageStates';
import { cn, formatDate, formatDateTime, formatVND } from '@/lib/utils';
import {
  ADJUSTMENT_TYPE_LABELS,
  AdjustmentFormValues,
  adjustmentSchema,
  BATCH_STATUS_LABELS,
  BatchStatus,
  MedicineBatch,
  TRANSACTION_TYPE_LABELS,
  unitLabel,
} from '@/types/pharmacy';
import { BatchStatusBadge, ExpiryBadge, TransactionTypeBadge } from './components/PharmacyBadges';
import { useIsPharmacist } from './usePharmacyRole';

type Tab = 'batches' | 'alerts' | 'ledger';

const TABS: { key: Tab; label: string; icon: React.ElementType }[] = [
  { key: 'batches', label: 'Lô thuốc', icon: Boxes },
  { key: 'alerts', label: 'Cảnh báo hạn dùng & tồn', icon: TriangleAlert },
  { key: 'ledger', label: 'Thẻ kho', icon: History },
];

export const InventoryPage: React.FC = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const tab = (TABS.find((t) => t.key === searchParams.get('tab'))?.key ?? 'batches') as Tab;
  const canWrite = useIsPharmacist();
  const [adjusting, setAdjusting] = useState<MedicineBatch | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const queryClient = useQueryClient();

  return (
    <div className="space-y-5">
      <PageTitle
        icon={Boxes}
        title="Kho thuốc theo lô"
        description="Lô được sắp theo hạn dùng tăng dần - thứ tự xuất kho FEFO (hết hạn trước, xuất trước)."
      />

      {message && (
        <Alert variant="success" onClick={() => setMessage(null)} className="cursor-pointer">
          {message}
        </Alert>
      )}

      <div className="flex flex-wrap gap-2">
        {TABS.map((t) => {
          const Icon = t.icon;
          return (
            <Button
              key={t.key}
              size="sm"
              variant={tab === t.key ? 'default' : 'outline'}
              className="gap-1.5"
              onClick={() => setSearchParams({ tab: t.key })}
            >
              <Icon className="h-4 w-4" /> {t.label}
            </Button>
          );
        })}
      </div>

      {tab === 'batches' && <BatchesTab canWrite={canWrite} onAdjust={setAdjusting} />}
      {tab === 'alerts' && <AlertsTab canWrite={canWrite} onAdjust={setAdjusting} />}
      {tab === 'ledger' && <LedgerTab />}

      {adjusting && (
        <AdjustmentModal
          batch={adjusting}
          onClose={() => setAdjusting(null)}
          onDone={(text) => {
            setAdjusting(null);
            setMessage(text);
            queryClient.invalidateQueries({ queryKey: ['pharmacy'] });
          }}
        />
      )}
    </div>
  );
};

// ==================== Tab: Lô thuốc ====================

function BatchesTab({ canWrite, onAdjust }: { canWrite: boolean; onAdjust: (b: MedicineBatch) => void }) {
  const [search, setSearch] = useState('');
  const [debounced, setDebounced] = useState('');
  const [status, setStatus] = useState<BatchStatus | ''>('ACTIVE');
  const [page, setPage] = useState(0);

  useEffect(() => {
    const t = setTimeout(() => {
      setDebounced(search.trim());
      setPage(0);
    }, 350);
    return () => clearTimeout(t);
  }, [search]);

  const params = { search: debounced, status, page, size: 20 };
  const query = useQuery({
    queryKey: ['pharmacy', 'batches', params],
    queryFn: () => pharmacyService.getBatches(params),
    placeholderData: keepPreviousData,
  });
  const pageData = query.data?.data;
  const batches = pageItems(pageData);

  return (
    <Card>
      <div className="flex flex-col gap-3 border-b border-slate-100 p-4 sm:flex-row">
        <div className="relative flex-1">
          <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Tìm theo tên thuốc, mã thuốc hoặc số lô..."
            className={`${inputClassName()} pl-9`}
          />
        </div>
        <select
          value={status}
          onChange={(e) => {
            setStatus(e.target.value as BatchStatus | '');
            setPage(0);
          }}
          className={`${inputClassName()} sm:w-56`}
        >
          <option value="">Tất cả trạng thái</option>
          {(Object.keys(BATCH_STATUS_LABELS) as BatchStatus[]).map((s) => (
            <option key={s} value={s}>
              {BATCH_STATUS_LABELS[s]}
            </option>
          ))}
        </select>
      </div>
      {query.isLoading ? (
        <LoadingRows />
      ) : query.isError ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} />
      ) : batches.length === 0 ? (
        <EmptyState title="Không có lô thuốc phù hợp" />
      ) : (
        <BatchTable batches={batches} canWrite={canWrite} onAdjust={onAdjust} />
      )}
      {pageData && (
        <Pagination page={page} totalPages={pageData.totalPages} totalElements={pageData.totalElements} onChange={setPage} />
      )}
    </Card>
  );
}

function BatchTable({ batches, canWrite, onAdjust }: {
  batches: MedicineBatch[];
  canWrite: boolean;
  onAdjust: (b: MedicineBatch) => void;
}) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full text-sm">
        <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
          <tr>
            <th className="px-4 py-3">Thuốc</th>
            <th className="px-4 py-3">Số lô</th>
            <th className="px-4 py-3">Hạn dùng</th>
            <th className="px-4 py-3 text-right">Tồn / Nhập</th>
            <th className="px-4 py-3 text-right">Giá nhập</th>
            <th className="px-4 py-3">Nhà cung cấp</th>
            <th className="px-4 py-3">Trạng thái</th>
            {canWrite && <th className="px-4 py-3" />}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {batches.map((b) => (
            <tr key={b.id} className={cn('hover:bg-slate-50/60', b.expiryState === 'EXPIRED' && b.status === 'ACTIVE' && 'bg-rose-50/40')}>
              <td className="px-4 py-3">
                <div className="font-semibold text-slate-800">{b.medicineName}</div>
                <div className="text-xs text-slate-500">{b.medicineCode}</div>
              </td>
              <td className="px-4 py-3 font-mono text-xs font-semibold">{b.batchCode}</td>
              <td className="px-4 py-3 text-xs">
                <div>{formatDate(b.expiryDate)}</div>
                {b.status === 'ACTIVE' && b.currentQuantity > 0 && (
                  <ExpiryBadge state={b.expiryState} expiryDate={b.expiryDate} daysToExpiry={b.daysToExpiry} />
                )}
              </td>
              <td className="px-4 py-3 text-right">
                <span className="font-semibold">{b.currentQuantity.toLocaleString('vi-VN')}</span>
                <span className="text-slate-400"> / {b.initialQuantity.toLocaleString('vi-VN')}</span>
                <div className="text-[11px] text-slate-400">{unitLabel(b.unit)}</div>
              </td>
              <td className="px-4 py-3 text-right text-xs">{formatVND(b.importPrice)}</td>
              <td className="px-4 py-3 text-xs">{b.supplierName ?? '—'}</td>
              <td className="px-4 py-3">
                <BatchStatusBadge status={b.status} />
              </td>
              {canWrite && (
                <td className="px-4 py-3 text-right">
                  {b.status !== 'EXPIRED' && (
                    <Button size="sm" variant="ghost" className="gap-1 text-xs" onClick={() => onAdjust(b)}>
                      <SlidersHorizontal className="h-3.5 w-3.5" /> Kiểm kê
                    </Button>
                  )}
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

// ==================== Tab: Cảnh báo ====================

function AlertsTab({ canWrite, onAdjust }: { canWrite: boolean; onAdjust: (b: MedicineBatch) => void }) {
  const [days, setDays] = useState(90);
  const alertsQuery = useQuery({
    queryKey: ['pharmacy', 'expiry-alerts', days],
    queryFn: () => pharmacyService.getExpiryAlerts(days),
  });
  const lowStockQuery = useQuery({ queryKey: ['pharmacy', 'low-stock'], queryFn: pharmacyService.getLowStock });
  const alerts = alertsQuery.data?.data;
  const lowStock = lowStockQuery.data?.data ?? [];

  return (
    <div className="space-y-5">
      <Card>
        <CardHeader className="pb-3">
          <CardTitle className="text-base text-rose-700">Lô đã quá hạn còn tồn - cần lập biên bản hủy</CardTitle>
        </CardHeader>
        <CardContent className="p-0">
          {alertsQuery.isLoading ? (
            <LoadingRows rows={2} />
          ) : alertsQuery.isError ? (
            <ErrorState error={alertsQuery.error} onRetry={() => alertsQuery.refetch()} />
          ) : !alerts || alerts.expired.length === 0 ? (
            <EmptyState title="Không có lô quá hạn còn tồn" />
          ) : (
            <BatchTable batches={alerts.expired} canWrite={canWrite} onAdjust={onAdjust} />
          )}
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex-row items-center justify-between space-y-0 pb-3">
          <CardTitle className="text-base text-amber-700">Lô cận hạn dùng</CardTitle>
          <div className="w-44 shrink-0">
            <select value={days} onChange={(e) => setDays(Number(e.target.value))} className={`${inputClassName()} h-9 text-xs`}>
              <option value={30}>Trong 30 ngày</option>
              <option value={90}>Trong 90 ngày</option>
              <option value={180}>Trong 180 ngày</option>
            </select>
          </div>
        </CardHeader>
        <CardContent className="p-0">
          {alertsQuery.isLoading ? (
            <LoadingRows rows={3} />
          ) : !alerts || alerts.expiring.length === 0 ? (
            <EmptyState title={`Không có lô nào hết hạn trong ${days} ngày tới`} />
          ) : (
            <BatchTable batches={alerts.expiring} canWrite={canWrite} onAdjust={onAdjust} />
          )}
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="pb-3">
          <CardTitle className="text-base">Thuốc dưới mức tồn tối thiểu</CardTitle>
        </CardHeader>
        <CardContent className="p-0">
          {lowStockQuery.isLoading ? (
            <LoadingRows rows={3} />
          ) : lowStockQuery.isError ? (
            <ErrorState error={lowStockQuery.error} onRetry={() => lowStockQuery.refetch()} />
          ) : lowStock.length === 0 ? (
            <EmptyState title="Tất cả thuốc đều đủ tồn tối thiểu" />
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Thuốc</th>
                    <th className="px-4 py-3 text-right">Tồn còn hạn</th>
                    <th className="px-4 py-3 text-right">Mức tối thiểu</th>
                    <th className="px-4 py-3 text-right">Cần bổ sung</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {lowStock.map((m) => (
                    <tr key={m.id}>
                      <td className="px-4 py-3">
                        <div className="font-semibold">{m.name}</div>
                        <div className="text-xs text-slate-500">{m.code}</div>
                      </td>
                      <td className="px-4 py-3 text-right font-bold text-amber-700">
                        {m.usableStock} {unitLabel(m.unit)}
                      </td>
                      <td className="px-4 py-3 text-right">{m.minStockAlert}</td>
                      <td className="px-4 py-3 text-right">≥ {Math.max(m.minStockAlert - m.usableStock, 0)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}

// ==================== Tab: Thẻ kho ====================

function LedgerTab() {
  const [type, setType] = useState('');
  const [page, setPage] = useState(0);
  const params = { type, page, size: 20 };
  const query = useQuery({
    queryKey: ['pharmacy', 'transactions', params],
    queryFn: () => pharmacyService.getTransactions(params),
    placeholderData: keepPreviousData,
  });
  const pageData = query.data?.data;
  const txs = pageItems(pageData);

  return (
    <Card>
      <div className="border-b border-slate-100 p-4">
        <select
          value={type}
          onChange={(e) => {
            setType(e.target.value);
            setPage(0);
          }}
          className={`${inputClassName()} sm:w-64`}
        >
          <option value="">Tất cả loại giao dịch</option>
          {Object.entries(TRANSACTION_TYPE_LABELS).map(([k, v]) => (
            <option key={k} value={k}>
              {v}
            </option>
          ))}
        </select>
      </div>
      {query.isLoading ? (
        <LoadingRows />
      ) : query.isError ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} />
      ) : txs.length === 0 ? (
        <EmptyState title="Chưa có giao dịch kho" />
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
              <tr>
                <th className="px-4 py-3">Thời gian</th>
                <th className="px-4 py-3">Loại</th>
                <th className="px-4 py-3">Thuốc / Lô</th>
                <th className="px-4 py-3 text-right">Số lượng</th>
                <th className="px-4 py-3 text-right">Tồn lô sau GD</th>
                <th className="px-4 py-3">Lý do</th>
                <th className="px-4 py-3">Người thực hiện</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {txs.map((t) => (
                <tr key={t.id}>
                  <td className="whitespace-nowrap px-4 py-3 text-xs">{formatDateTime(t.createdAt)}</td>
                  <td className="px-4 py-3">
                    <TransactionTypeBadge type={t.transactionType} />
                  </td>
                  <td className="px-4 py-3">
                    <div className="font-semibold">{t.medicineName}</div>
                    <div className="font-mono text-xs text-slate-500">{t.batchCode}</div>
                  </td>
                  <td className={cn('px-4 py-3 text-right font-bold', t.quantity >= 0 ? 'text-emerald-700' : 'text-rose-700')}>
                    {t.quantity > 0 ? `+${t.quantity}` : t.quantity}
                  </td>
                  <td className="px-4 py-3 text-right">{t.balanceAfter}</td>
                  <td className="max-w-xs px-4 py-3 text-xs text-slate-600">{t.reason ?? '—'}</td>
                  <td className="px-4 py-3 text-xs">{t.performedByName}</td>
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
  );
}

// ==================== Hộp thoại kiểm kê ====================

function AdjustmentModal({ batch, onClose, onDone }: {
  batch: MedicineBatch;
  onClose: () => void;
  onDone: (message: string) => void;
}) {
  const isExpired = batch.expiryState === 'EXPIRED';
  const {
    register,
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<AdjustmentFormValues>({
    resolver: zodResolver(adjustmentSchema),
    defaultValues: { type: isExpired ? 'EXPIRE_WRITE_OFF' : 'ADJUST_OUT', quantity: undefined, reason: '' },
  });
  const type = useWatch({ control, name: 'type' });

  const mutation = useMutation({
    mutationFn: (v: AdjustmentFormValues) =>
      pharmacyService.adjustStock({
        batchId: batch.id,
        type: v.type,
        quantity: v.type === 'EXPIRE_WRITE_OFF' ? undefined : v.quantity,
        reason: v.reason,
      }),
    onSuccess: (res) => onDone(res.message),
  });
  const submit = handleSubmit((v) => mutation.mutate(v));

  return (
    <Modal
      open
      onClose={onClose}
      title="Điều chỉnh kiểm kê tồn kho"
      description={`${batch.medicineName} · Lô ${batch.batchCode} · Tồn hiện tại ${batch.currentQuantity} ${unitLabel(batch.unit)}`}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>
            Hủy
          </Button>
          <Button variant={type === 'ADJUST_IN' ? 'default' : 'destructive'} isLoading={mutation.isPending} onClick={submit}>
            Xác nhận điều chỉnh
          </Button>
        </>
      }
    >
      <form className="space-y-4" onSubmit={submit}>
        {mutation.isError && <Alert variant="destructive">{getApiErrorMessage(mutation.error, 'Không điều chỉnh được tồn kho.')}</Alert>}
        <Alert variant="warning">Mọi điều chỉnh đều được ghi vào thẻ kho và nhật ký kiểm toán, không thể xóa.</Alert>
        <FormField label="Loại điều chỉnh" htmlFor="type" required error={errors.type?.message}>
          <select id="type" {...register('type')} className={inputClassName(!!errors.type)}>
            {(Object.keys(ADJUSTMENT_TYPE_LABELS) as (keyof typeof ADJUSTMENT_TYPE_LABELS)[])
              .filter((k) => (isExpired ? k !== 'ADJUST_IN' : k !== 'EXPIRE_WRITE_OFF'))
              .map((k) => (
                <option key={k} value={k}>
                  {ADJUSTMENT_TYPE_LABELS[k]}
                </option>
              ))}
          </select>
        </FormField>
        {type === 'EXPIRE_WRITE_OFF' ? (
          <p className="rounded-lg bg-rose-50 p-3 text-sm text-rose-800">
            Toàn bộ <strong>{batch.currentQuantity} {unitLabel(batch.unit)}</strong> của lô sẽ được hủy và lô chuyển sang trạng thái “Đã hủy”.
          </p>
        ) : (
          <FormField label="Số lượng" htmlFor="quantity" required error={errors.quantity?.message}>
            <input id="quantity" type="number" min={1} {...register('quantity')} className={inputClassName(!!errors.quantity)} />
          </FormField>
        )}
        <FormField label="Lý do / Số biên bản" htmlFor="reason" required error={errors.reason?.message}>
          <textarea id="reason" rows={3} {...register('reason')} className={`${inputClassName(!!errors.reason)} h-auto py-2`} />
        </FormField>
      </form>
    </Modal>
  );
}

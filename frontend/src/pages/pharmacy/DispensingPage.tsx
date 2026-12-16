import React, { useEffect, useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertTriangle, CheckCircle2, PackageCheck, Search, Stethoscope } from 'lucide-react';
import { pharmacyService, pageItems } from '@/services/pharmacyService';
import { getApiErrorMessage } from '@/services/authService';
import { Card } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { Alert } from '@/components/ui/Alert';
import { Modal } from '@/components/ui/Modal';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { EmptyState, ErrorState, LoadingRows, PageTitle, Pagination } from '@/components/feedback/PageStates';
import { cn, formatDate, formatDateTime, formatVND } from '@/lib/utils';
import {
  DispenseFormValues,
  DispensingDetail,
  DispensingLine,
  DispensingStatus,
  dispenseSchema,
  unitLabel,
} from '@/types/pharmacy';
import { GENDER_LABELS, USAGE_ROUTE_LABELS } from '@/types/portal';

const TABS: { value: DispensingStatus; label: string }[] = [
  { value: 'ACTIVE', label: 'Chờ cấp phát' },
  { value: 'DISPENSED', label: 'Đã cấp phát' },
];

/** Quầy cấp phát thuốc theo đơn: hàng chờ (đơn cũ nhất trước) và lịch sử đã cấp phát. */
export const DispensingPage: React.FC = () => {
  const [status, setStatus] = useState<DispensingStatus>('ACTIVE');
  const [searchInput, setSearchInput] = useState('');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [openId, setOpenId] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  useEffect(() => {
    const t = setTimeout(() => {
      setSearch(searchInput.trim());
      setPage(0);
    }, 350);
    return () => clearTimeout(t);
  }, [searchInput]);

  const params = { status, search, page, size: 15 };
  const query = useQuery({
    queryKey: ['pharmacy', 'dispensing', params],
    queryFn: () => pharmacyService.getDispensingQueue(params),
    // Chỉ giữ dữ liệu cũ khi đổi trang/tìm kiếm trong cùng tab; đổi tab thì hiện trạng thái đang tải
    placeholderData: (prev, prevQuery) =>
      (prevQuery?.queryKey[2] as typeof params | undefined)?.status === status ? keepPreviousData(prev) : undefined,
    refetchInterval: status === 'ACTIVE' ? 30000 : false,
  });
  const pageData = query.data?.data;
  const rows = pageItems(pageData);

  return (
    <div className="space-y-5">
      <PageTitle
        icon={Stethoscope}
        title="Cấp phát thuốc theo đơn"
        description="Chỉ hiển thị đơn thuốc của lượt khám đã hoàn tất. Thuốc được xuất theo nguyên tắc FEFO (hết hạn trước, xuất trước)."
      />

      {message && (
        <Alert variant="success" onClick={() => setMessage(null)} className="cursor-pointer">
          {message}
        </Alert>
      )}

      <Card>
        <div className="flex flex-col gap-3 border-b border-slate-100 p-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex gap-2">
            {TABS.map((t) => (
              <Button
                key={t.value}
                size="sm"
                variant={status === t.value ? 'default' : 'outline'}
                onClick={() => {
                  setStatus(t.value);
                  setPage(0);
                }}
              >
                {t.label}
              </Button>
            ))}
          </div>
          <div className="relative w-full sm:w-80">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Mã đơn, tên hoặc mã bệnh nhân..."
              className={`${inputClassName()} pl-9`}
            />
          </div>
        </div>

        {query.isLoading ? (
          <LoadingRows />
        ) : query.isError ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        ) : rows.length === 0 ? (
          <EmptyState
            title={status === 'ACTIVE' ? 'Không có đơn thuốc chờ cấp phát' : 'Chưa có đơn thuốc đã cấp phát'}
            description={search ? 'Thử tìm với từ khóa khác.' : undefined}
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Mã đơn</th>
                  <th className="px-4 py-3">Bệnh nhân</th>
                  <th className="px-4 py-3">Chẩn đoán</th>
                  <th className="px-4 py-3">Bác sĩ kê đơn</th>
                  <th className="px-4 py-3 text-right">Số thuốc</th>
                  <th className="px-4 py-3">{status === 'ACTIVE' ? 'Ngày kê' : 'Cấp phát lúc'}</th>
                  <th className="px-4 py-3 text-right" />
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {rows.map((r) => (
                  <tr key={r.prescriptionId} className="hover:bg-slate-50/60">
                    <td className="px-4 py-3">
                      <div className="font-mono text-xs font-semibold text-slate-700">{r.prescriptionCode}</div>
                      {r.dispenseCode && <div className="font-mono text-[11px] text-emerald-700">{r.dispenseCode}</div>}
                    </td>
                    <td className="px-4 py-3">
                      <div className="font-semibold text-slate-800">{r.patientName ?? '—'}</div>
                      <div className="text-xs text-slate-500">{r.patientCode}</div>
                    </td>
                    <td className="max-w-xs truncate px-4 py-3 text-slate-600" title={r.diagnosis}>
                      {r.diagnosis ?? '—'}
                    </td>
                    <td className="px-4 py-3 text-slate-600">{r.doctorName ?? '—'}</td>
                    <td className="px-4 py-3 text-right">{r.itemCount}</td>
                    <td className="px-4 py-3 text-xs text-slate-500">
                      {formatDateTime(status === 'ACTIVE' ? r.prescribedAt : r.dispensedAt ?? r.prescribedAt)}
                    </td>
                    <td className="px-4 py-3 text-right">
                      <Button size="sm" variant={r.status === 'ACTIVE' ? 'default' : 'ghost'} onClick={() => setOpenId(r.prescriptionId)}>
                        {r.status === 'ACTIVE' ? 'Cấp phát' : 'Xem phiếu'}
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

      {openId && (
        <DispensingModal
          prescriptionId={openId}
          onClose={() => setOpenId(null)}
          onDispensed={(text) => {
            setOpenId(null);
            setMessage(text);
          }}
        />
      )}
    </div>
  );
};

function doseSummary(l: DispensingLine): string {
  const parts = [
    ['Sáng', l.morningDose],
    ['Trưa', l.noonDose],
    ['Chiều', l.eveningDose],
    ['Tối', l.nightDose],
  ]
    .filter(([, v]) => v && v !== '0')
    .map(([k, v]) => `${k} ${v}`);
  return parts.join(' · ');
}

function DispensingModal({
  prescriptionId,
  onClose,
  onDispensed,
}: {
  prescriptionId: string;
  onClose: () => void;
  onDispensed: (message: string) => void;
}) {
  const queryClient = useQueryClient();
  const query = useQuery({
    queryKey: ['pharmacy', 'dispensing', 'detail', prescriptionId],
    queryFn: () => pharmacyService.getDispensingDetail(prescriptionId),
    // Thu ngân có thể vừa thu tiền xong: luôn lấy trạng thái thanh toán và tồn kho mới nhất khi mở đơn
    refetchOnMount: 'always',
  });
  const detail = query.data?.data;
  const pending = !!detail && !detail.dispensation;

  const {
    register,
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<DispenseFormValues>({
    resolver: zodResolver(dispenseSchema),
    defaultValues: { confirmAllergyWarning: false, notes: '' },
  });
  const confirmAllergy = useWatch({ control, name: 'confirmAllergyWarning' });

  const mutation = useMutation({
    mutationFn: (v: DispenseFormValues) =>
      pharmacyService.dispense(prescriptionId, {
        confirmAllergyWarning: v.confirmAllergyWarning,
        notes: v.notes || undefined,
      }),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['pharmacy'] });
      const d = res.data.dispensation;
      onDispensed(
        `${res.message}: đơn ${res.data.prescriptionCode} → phiếu ${d?.dispenseCode ?? ''}, tiền thuốc ${formatVND(d?.totalAmount ?? 0)}`
      );
    },
  });
  const submit = handleSubmit((v) => mutation.mutate(v));
  const blockedByAllergy = !!detail?.allergyRisk && !confirmAllergy;

  return (
    <Modal
      open
      size="xl"
      onClose={onClose}
      title={detail ? `Đơn thuốc ${detail.prescriptionCode}` : 'Đơn thuốc'}
      description={detail ? `Kê ngày ${formatDateTime(detail.prescribedAt)} · ${detail.doctorName ?? ''}` : undefined}
      footer={
        pending ? (
          <>
            <Button variant="outline" onClick={onClose}>
              Đóng
            </Button>
            <Button
              className="gap-2"
              isLoading={mutation.isPending}
              disabled={!detail?.canDispense || blockedByAllergy}
              onClick={submit}
            >
              <PackageCheck className="h-4 w-4" /> Xác nhận cấp phát
            </Button>
          </>
        ) : (
          <Button variant="outline" onClick={onClose}>
            Đóng
          </Button>
        )
      }
    >
      {query.isLoading ? (
        <LoadingRows rows={4} />
      ) : query.isError ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} />
      ) : detail ? (
        <div className="space-y-4 text-sm">
          <PatientPanel detail={detail} />

          {detail.allergyRisk && (
            <Alert variant="destructive" title="Cảnh báo dị ứng thuốc">
              {detail.allergyMessage}
              {detail.allergyMatches.length > 0 && <div className="mt-1 font-semibold">{detail.allergyMatches.join(', ')}</div>}
            </Alert>
          )}

          {pending ? <PendingLines detail={detail} /> : <DispensedLines detail={detail} />}

          {detail.advice && (
            <p className="rounded-lg bg-teal-50 p-3 text-teal-800">
              <strong>Lời dặn của bác sĩ:</strong> {detail.advice}
            </p>
          )}

          {pending && (
            <form className="space-y-3" onSubmit={submit}>
              {!detail.canDispense && detail.blockingReason && (
                <Alert variant="warning" title="Chưa thể cấp phát">
                  {detail.blockingReason}
                </Alert>
              )}
              {mutation.isError && (
                <Alert variant="destructive">{getApiErrorMessage(mutation.error, 'Không cấp phát được đơn thuốc.')}</Alert>
              )}
              {detail.allergyRisk && (
                <label className="flex items-start gap-2 rounded-lg border border-rose-200 bg-rose-50 p-3 text-rose-800">
                  <input type="checkbox" className="mt-0.5 h-4 w-4" {...register('confirmAllergyWarning')} />
                  <span>Tôi đã trao đổi với bác sĩ kê đơn và xác nhận vẫn cấp phát đơn thuốc này.</span>
                </label>
              )}
              <FormField label="Ghi chú cấp phát" htmlFor="notes" error={errors.notes?.message}>
                <input
                  id="notes"
                  {...register('notes')}
                  placeholder="VD: Đã hướng dẫn bệnh nhân cách dùng"
                  className={inputClassName(!!errors.notes)}
                />
              </FormField>
              <p className="text-xs text-slate-500">
                Hệ thống chưa kiểm tra thanh toán tiền thuốc (hóa đơn chưa hỗ trợ dòng thuốc). Vui lòng thu tiền thuốc theo
                quy trình của quầy trước khi giao thuốc.
              </p>
            </form>
          )}
        </div>
      ) : null}
    </Modal>
  );
}

function PatientPanel({ detail }: { detail: DispensingDetail }) {
  return (
    <div className="grid grid-cols-2 gap-3 rounded-lg border border-slate-200 bg-slate-50 p-3 sm:grid-cols-4">
      <Info label="Bệnh nhân" value={detail.patientName} sub={detail.patientCode} />
      <Info
        label="Ngày sinh / Giới tính"
        value={detail.patientDateOfBirth ? formatDate(detail.patientDateOfBirth) : '—'}
        sub={detail.patientGender ? GENDER_LABELS[detail.patientGender] ?? detail.patientGender : undefined}
      />
      <Info label="Chẩn đoán" value={detail.diagnosis} className="col-span-2" />
      <Info
        label="Tiền sử dị ứng"
        value={detail.patientAllergies || 'Chưa ghi nhận'}
        className="col-span-2 sm:col-span-4"
        highlight={detail.allergyRisk}
      />
    </div>
  );
}

function Info({
  label,
  value,
  sub,
  className,
  highlight,
}: {
  label: string;
  value?: string;
  sub?: string;
  className?: string;
  highlight?: boolean;
}) {
  return (
    <div className={className}>
      <div className="text-[11px] font-semibold uppercase text-slate-500">{label}</div>
      <div className={cn('font-semibold text-slate-800', highlight && 'text-amber-700')}>{value || '—'}</div>
      {sub && <div className="text-xs text-slate-500">{sub}</div>}
    </div>
  );
}

function PendingLines({ detail }: { detail: DispensingDetail }) {
  return (
    <div className="overflow-x-auto rounded-lg border border-slate-200">
      <table className="w-full text-sm">
        <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
          <tr>
            <th className="px-3 py-2">Thuốc & cách dùng</th>
            <th className="px-3 py-2 text-right">Số lượng</th>
            <th className="px-3 py-2 text-right">Tồn dùng được</th>
            <th className="px-3 py-2">Lô sẽ xuất (FEFO)</th>
            <th className="px-3 py-2 text-right">Thành tiền</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100 align-top">
          {detail.lines.map((l) => (
            <tr key={l.prescriptionItemId} className={cn(!l.sufficient && 'bg-rose-50/60')}>
              <td className="px-3 py-2">
                <div className="font-semibold">{l.medicineName}</div>
                <div className="text-xs text-slate-500">
                  {[USAGE_ROUTE_LABELS[l.usageRoute ?? ''] ?? l.usageRoute, doseSummary(l), l.usageTiming, l.daysCount ? `${l.daysCount} ngày` : null]
                    .filter(Boolean)
                    .join(' · ')}
                </div>
                {l.instructions && <div className="text-xs text-slate-500">{l.instructions}</div>}
              </td>
              <td className="px-3 py-2 text-right font-semibold">
                {l.quantity} {unitLabel(l.unit)}
              </td>
              <td className={cn('px-3 py-2 text-right', l.sufficient ? 'text-slate-600' : 'font-semibold text-rose-600')}>
                {l.availableQuantity}
                {!l.sufficient && (
                  <div className="flex items-center justify-end gap-1 text-xs">
                    <AlertTriangle className="h-3 w-3" /> Không đủ
                  </div>
                )}
              </td>
              <td className="px-3 py-2 text-xs">
                {l.allocations.length === 0 ? (
                  <span className="text-slate-400">—</span>
                ) : (
                  l.allocations.map((a) => (
                    <div key={a.batchId}>
                      <span className="font-mono font-semibold">{a.batchCode}</span> × {a.quantity}{' '}
                      <span className="text-slate-500">(HSD {formatDate(a.expiryDate)})</span>
                    </div>
                  ))
                )}
              </td>
              <td className="px-3 py-2 text-right">{l.estimatedAmount != null ? formatVND(l.estimatedAmount) : '—'}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr className="font-bold">
            <td colSpan={4} className="px-3 py-2 text-right">
              Tiền thuốc dự kiến
            </td>
            <td className="px-3 py-2 text-right">{formatVND(detail.estimatedTotal)}</td>
          </tr>
        </tfoot>
      </table>
    </div>
  );
}

function DispensedLines({ detail }: { detail: DispensingDetail }) {
  const d = detail.dispensation;
  if (!d) {
    return (
      <Alert variant="warning" title="Không có phiếu cấp phát">
        {detail.blockingReason ?? 'Đơn thuốc không ở trạng thái chờ cấp phát.'}
      </Alert>
    );
  }
  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-3 rounded-lg border border-emerald-200 bg-emerald-50 p-3 text-emerald-800">
        <CheckCircle2 className="h-5 w-5" />
        <span>
          Phiếu <strong className="font-mono">{d.dispenseCode}</strong> · {formatDateTime(d.dispensedAt)} ·{' '}
          {d.dispensedByName ?? '—'}
        </span>
        {d.allergyWarningAcknowledged && <Badge variant="warning">Đã xác nhận cảnh báo dị ứng</Badge>}
      </div>
      <div className="overflow-x-auto rounded-lg border border-slate-200">
        <table className="w-full text-sm">
          <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
            <tr>
              <th className="px-3 py-2">Thuốc</th>
              <th className="px-3 py-2">Số lô</th>
              <th className="px-3 py-2">Hạn dùng</th>
              <th className="px-3 py-2 text-right">Số lượng</th>
              <th className="px-3 py-2 text-right">Đơn giá</th>
              <th className="px-3 py-2 text-right">Thành tiền</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {d.items.map((i, idx) => (
              <tr key={`${i.batchCode}-${idx}`}>
                <td className="px-3 py-2 font-semibold">{i.medicineName}</td>
                <td className="px-3 py-2 font-mono text-xs">{i.batchCode}</td>
                <td className="px-3 py-2">{formatDate(i.expiryDate)}</td>
                <td className="px-3 py-2 text-right">
                  {i.quantity} {unitLabel(i.unit)}
                </td>
                <td className="px-3 py-2 text-right">{formatVND(i.unitPrice)}</td>
                <td className="px-3 py-2 text-right">{formatVND(i.amount)}</td>
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr className="font-bold">
              <td colSpan={5} className="px-3 py-2 text-right">
                Tổng tiền thuốc
              </td>
              <td className="px-3 py-2 text-right">{formatVND(d.totalAmount)}</td>
            </tr>
          </tfoot>
        </table>
      </div>
      {d.notes && <p className="text-slate-600">Ghi chú: {d.notes}</p>}
    </div>
  );
}

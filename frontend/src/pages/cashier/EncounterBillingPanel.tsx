import React from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { FilePlus2, RefreshCw, Stethoscope, Wallet } from 'lucide-react';
import { billingService } from '@/services/billingService';
import { getApiErrorMessage } from '@/services/authService';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { ErrorState, LoadingRows } from '@/components/feedback/PageStates';
import { BillableEncounter, Invoice } from '@/types/billing';
import { formatDateTime, formatVND, todayIso } from '@/lib/utils';

const STATE_BADGE: Record<BillableEncounter['billingState'], { label: string; className: string }> = {
  NOT_BILLED: { label: 'Chưa lập hóa đơn', className: 'bg-slate-100 text-slate-700 border-slate-300' },
  NEEDS_UPDATE: { label: 'Có dịch vụ mới', className: 'bg-amber-50 text-amber-700 border-amber-300' },
  UNPAID: { label: 'Chờ thu tiền', className: 'bg-sky-50 text-sky-700 border-sky-200' },
  PAID: { label: 'Đã thanh toán', className: 'bg-emerald-50 text-emerald-700 border-emerald-200' },
};

const ENCOUNTER_STATUS: Record<string, string> = {
  IN_PROGRESS: 'Đang khám',
  COMPLETED: 'Đã khám xong',
};

interface Props {
  /** Mở hộp thoại thu tiền cho hóa đơn vừa lập / đang chờ thu. */
  onInvoiceReady: (invoice: Invoice) => void;
  /** Giới hạn số dòng (dùng trên bảng điều khiển). */
  limit?: number;
  compact?: boolean;
}

/**
 * Lượt khám trong ngày ở quầy thu ngân: lập hóa đơn từ lượt khám (phí khám + chỉ định CLS phát sinh)
 * rồi chuyển thẳng sang thu tiền.
 */
export const EncounterBillingPanel: React.FC<Props> = ({ onInvoiceReady, limit, compact }) => {
  const queryClient = useQueryClient();
  const [date, setDate] = React.useState(todayIso());
  const [showPaid, setShowPaid] = React.useState(false);

  const query = useQuery({
    queryKey: ['billing', 'billable-encounters', date],
    queryFn: () => billingService.getBillableEncounters(date),
    refetchInterval: 30000,
  });

  const billMutation = useMutation({
    mutationFn: (encounterId: string) => billingService.createInvoiceFromEncounter(encounterId),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['billing'] });
      onInvoiceReady(res.data);
    },
  });

  const openUnpaid = useMutation({
    mutationFn: (invoiceId: string) => billingService.getInvoiceById(invoiceId),
    onSuccess: (res) => onInvoiceReady(res.data),
  });

  const all = query.data?.data ?? [];
  const filtered = showPaid ? all : all.filter((e) => e.billingState !== 'PAID');
  const rows = limit ? filtered.slice(0, limit) : filtered;
  const actionError = billMutation.error ?? openUnpaid.error;

  return (
    <Card className="border-slate-200 bg-white">
      <CardHeader className="pb-3 border-b border-slate-100">
        <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <CardTitle className="text-sm font-bold text-slate-800 flex items-center gap-2">
              <Stethoscope className="h-4 w-4 text-teal-600" /> Lập hóa đơn từ lượt khám
            </CardTitle>
            <CardDescription className="text-xs">
              Hóa đơn tự gồm phí khám + các chỉ định cận lâm sàng bác sĩ đã ra. Giá tính trên máy chủ.
            </CardDescription>
          </div>
          {!compact && (
            <div className="flex items-center gap-2">
              <input
                type="date"
                value={date}
                max={todayIso()}
                onChange={(e) => setDate(e.target.value || todayIso())}
                className="h-8 rounded-md border border-slate-300 px-2 text-xs"
                aria-label="Ngày khám"
              />
              <label className="flex items-center gap-1 text-xs text-slate-600">
                <input type="checkbox" checked={showPaid} onChange={(e) => setShowPaid(e.target.checked)} />
                Hiện đã thu
              </label>
              <Button size="sm" variant="outline" className="h-8 gap-1 text-xs" onClick={() => query.refetch()} disabled={query.isFetching}>
                <RefreshCw className={`h-3.5 w-3.5 ${query.isFetching ? 'animate-spin' : ''}`} />
              </Button>
            </div>
          )}
        </div>
      </CardHeader>
      <CardContent className="p-0">
        {actionError && (
          <div className="m-3 rounded-lg border border-rose-200 bg-rose-50 p-2.5 text-xs text-rose-700">
            {getApiErrorMessage(actionError, 'Không lập được hóa đơn. Vui lòng thử lại.')}
          </div>
        )}
        {query.isError ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} fallback="Không tải được danh sách lượt khám." />
        ) : query.isLoading ? (
          <LoadingRows rows={3} />
        ) : rows.length === 0 ? (
          <div className="py-8 text-center text-xs italic text-slate-400">
            {all.length === 0 ? 'Chưa có lượt khám nào trong ngày.' : 'Tất cả lượt khám trong ngày đã thu tiền xong.'}
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-xs">
              <thead className="bg-slate-50 text-left text-slate-500">
                <tr>
                  <th className="px-4 py-2.5 font-semibold">Lượt khám</th>
                  <th className="px-4 py-2.5 font-semibold">Bệnh nhân</th>
                  <th className="px-4 py-2.5 font-semibold">Hóa đơn</th>
                  <th className="px-4 py-2.5 font-semibold">Tình trạng</th>
                  <th className="px-4 py-2.5 text-right font-semibold">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {rows.map((e) => {
                  const badge = STATE_BADGE[e.billingState];
                  const unpaid = e.invoices.find((i) => i.status === 'UNPAID');
                  const busy =
                    (billMutation.isPending && billMutation.variables === e.encounterId) ||
                    (openUnpaid.isPending && openUnpaid.variables === unpaid?.invoiceId);
                  const needsBilling = e.billingState === 'NOT_BILLED' || e.billingState === 'NEEDS_UPDATE';
                  return (
                    <tr key={e.encounterId} className="hover:bg-slate-50/60">
                      <td className="px-4 py-2.5">
                        <div className="font-mono font-semibold text-slate-800">{e.encounterCode}</div>
                        <div className="text-[11px] text-slate-500">
                          {formatDateTime(e.encounterDateTime)} • {ENCOUNTER_STATUS[e.encounterStatus] ?? e.encounterStatus}
                        </div>
                      </td>
                      <td className="px-4 py-2.5">
                        <div className="font-semibold text-slate-900">{e.patientName ?? '—'}</div>
                        <div className="text-[11px] text-slate-500">
                          {e.patientCode}
                          {e.doctorName ? ` • ${e.doctorName}` : ''}
                        </div>
                      </td>
                      <td className="px-4 py-2.5">
                        {e.invoices.length === 0 ? (
                          <span className="text-slate-400">—</span>
                        ) : (
                          <ul className="space-y-0.5">
                            {e.invoices.map((i) => (
                              <li key={i.invoiceId} className="font-mono text-[11px]">
                                {i.invoiceCode}: <span className={i.status === 'CANCELLED' ? 'line-through text-slate-400' : 'font-semibold'}>{formatVND(i.totalAmount)}</span>
                              </li>
                            ))}
                          </ul>
                        )}
                      </td>
                      <td className="px-4 py-2.5">
                        <Badge variant="outline" className={`text-[11px] ${badge.className}`}>{badge.label}</Badge>
                        {e.unbilledOrderCount > 0 && (
                          <div className="mt-0.5 text-[11px] text-amber-700">{e.unbilledOrderCount} chỉ định chưa tính tiền</div>
                        )}
                      </td>
                      <td className="px-4 py-2.5 text-right">
                        {needsBilling ? (
                          <Button
                            size="sm"
                            className="h-7 gap-1 text-[11px]"
                            isLoading={busy}
                            disabled={billMutation.isPending || openUnpaid.isPending}
                            onClick={() => billMutation.mutate(e.encounterId)}
                          >
                            {!busy && <FilePlus2 className="h-3.5 w-3.5" />}
                            {e.billingState === 'NEEDS_UPDATE' ? 'Cập nhật hóa đơn' : 'Lập hóa đơn'}
                          </Button>
                        ) : unpaid ? (
                          <Button
                            size="sm"
                            variant="outline"
                            className="h-7 gap-1 text-[11px]"
                            isLoading={busy}
                            disabled={billMutation.isPending || openUnpaid.isPending}
                            onClick={() => openUnpaid.mutate(unpaid.invoiceId)}
                          >
                            {!busy && <Wallet className="h-3.5 w-3.5" />} Thu tiền
                          </Button>
                        ) : (
                          <span className="text-[11px] text-emerald-700">Đã thu đủ</span>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </CardContent>
    </Card>
  );
};

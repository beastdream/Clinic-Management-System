import React, { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { Receipt } from 'lucide-react';
import { portalService } from '@/services/portalService';
import { pageItems } from '@/services/pharmacyService';
import { Card } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { Modal } from '@/components/ui/Modal';
import { EmptyState, ErrorState, LoadingRows, PageTitle, Pagination } from '@/components/feedback/PageStates';
import { formatDateTime, formatVND } from '@/lib/utils';
import { INVOICE_STATUS_LABELS } from '@/types/portal';

export const PortalInvoicesPage: React.FC = () => {
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const [viewingId, setViewingId] = useState<string | null>(null);
  const params = { status, page, size: 10 };
  const query = useQuery({
    queryKey: ['portal', 'invoices', params],
    queryFn: () => portalService.getInvoices(params),
    placeholderData: keepPreviousData,
  });
  const pageData = query.data?.data;
  const invoices = pageItems(pageData);

  return (
    <div className="space-y-5">
      <PageTitle icon={Receipt} title="Hóa đơn viện phí" description="Tra cứu hóa đơn và biên lai thanh toán của bạn." />
      <Card>
        <div className="flex flex-wrap gap-2 border-b border-slate-100 p-4">
          {['', 'UNPAID', 'PAID', 'CANCELLED'].map((s) => (
            <Button
              key={s || 'all'}
              size="sm"
              variant={status === s ? 'default' : 'outline'}
              onClick={() => {
                setStatus(s);
                setPage(0);
              }}
            >
              {s ? INVOICE_STATUS_LABELS[s] : 'Tất cả'}
            </Button>
          ))}
        </div>
        {query.isLoading ? (
          <LoadingRows />
        ) : query.isError ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        ) : invoices.length === 0 ? (
          <EmptyState title="Không có hóa đơn" />
        ) : (
          <ul className="divide-y divide-slate-100">
            {invoices.map((inv) => (
              <li key={inv.id} className="flex flex-col gap-2 px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
                <div>
                  <p className="font-mono text-xs font-semibold text-slate-700">{inv.invoiceCode}</p>
                  <p className="text-xs text-slate-500">{formatDateTime(inv.createdAt)}</p>
                </div>
                <div className="flex items-center gap-3">
                  <span className="font-bold text-slate-900">{formatVND(inv.totalAmount)}</span>
                  <Badge variant={inv.status === 'PAID' ? 'success' : inv.status === 'UNPAID' ? 'warning' : 'secondary'}>
                    {INVOICE_STATUS_LABELS[inv.status] ?? inv.status}
                  </Badge>
                  <Button size="sm" variant="ghost" onClick={() => setViewingId(inv.id)}>
                    Chi tiết
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        )}
        {pageData && (
          <Pagination page={page} totalPages={pageData.totalPages} totalElements={pageData.totalElements} onChange={setPage} />
        )}
      </Card>
      {viewingId && <InvoiceDetailModal id={viewingId} onClose={() => setViewingId(null)} />}
    </div>
  );
};

function InvoiceDetailModal({ id, onClose }: { id: string; onClose: () => void }) {
  const query = useQuery({ queryKey: ['portal', 'invoice', id], queryFn: () => portalService.getInvoice(id) });
  const inv = query.data?.data;

  return (
    <Modal open size="lg" onClose={onClose} title={inv ? `Hóa đơn ${inv.invoiceCode}` : 'Chi tiết hóa đơn'}>
      {query.isLoading ? (
        <LoadingRows rows={3} />
      ) : query.isError ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} />
      ) : inv ? (
        <div className="space-y-4 text-sm">
          <table className="w-full">
            <thead className="border-b border-slate-200 text-left text-xs font-semibold uppercase text-slate-500">
              <tr>
                <th className="py-2">Dịch vụ</th>
                <th className="py-2 text-right">SL</th>
                <th className="py-2 text-right">Đơn giá</th>
                <th className="py-2 text-right">Thành tiền</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {inv.items.map((i, idx) => (
                <tr key={i.id ?? idx}>
                  <td className="py-2">{i.serviceName}</td>
                  <td className="py-2 text-right">{i.quantity}</td>
                  <td className="py-2 text-right">{formatVND(i.unitPrice)}</td>
                  <td className="py-2 text-right">{formatVND(i.totalPrice)}</td>
                </tr>
              ))}
            </tbody>
            <tfoot className="font-bold">
              <tr>
                <td colSpan={3} className="py-2 text-right">Tổng cộng</td>
                <td className="py-2 text-right">{formatVND(inv.totalAmount)}</td>
              </tr>
              <tr className="text-emerald-700">
                <td colSpan={3} className="py-1 text-right">Đã thanh toán</td>
                <td className="py-1 text-right">{formatVND(inv.paidAmount)}</td>
              </tr>
            </tfoot>
          </table>
          {inv.payments.length > 0 && (
            <div className="space-y-2">
              <p className="text-xs font-semibold uppercase text-slate-500">Biên lai thanh toán</p>
              {inv.payments.map((p) => (
                <div key={p.id} className="flex justify-between rounded-lg border border-slate-200 p-3 text-xs">
                  <span>
                    <span className="font-mono font-semibold">{p.paymentCode}</span> ·{' '}
                    {p.paymentMethod === 'CASH' ? 'Tiền mặt' : 'Chuyển khoản'} · {formatDateTime(p.createdAt)}
                  </span>
                  <span className="font-bold">{formatVND(p.amount)}</span>
                </div>
              ))}
            </div>
          )}
          {inv.status === 'UNPAID' && (
            <p className="rounded-lg bg-amber-50 p-3 text-amber-800">Vui lòng thanh toán tại quầy Thu ngân trước khi nhận thuốc hoặc làm xét nghiệm.</p>
          )}
          {inv.status === 'CANCELLED' && inv.cancellationReason && (
            <p className="rounded-lg bg-slate-100 p-3 text-slate-600">Lý do hủy: {inv.cancellationReason}</p>
          )}
        </div>
      ) : null}
    </Modal>
  );
}

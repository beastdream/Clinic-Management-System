import React from 'react';
import { useQuery } from '@tanstack/react-query';
import { Pill } from 'lucide-react';
import { portalService } from '@/services/portalService';
import { Card, CardContent, CardHeader } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';
import { EmptyState, ErrorState, LoadingRows, PageTitle } from '@/components/feedback/PageStates';
import { formatDate } from '@/lib/utils';
import { unitLabel } from '@/types/pharmacy';
import { PRESCRIPTION_STATUS_LABELS, USAGE_ROUTE_LABELS } from '@/types/portal';

const DOSE_COLUMNS = [
  { key: 'morningDose', label: 'Sáng' },
  { key: 'noonDose', label: 'Trưa' },
  { key: 'eveningDose', label: 'Chiều' },
  { key: 'nightDose', label: 'Tối' },
] as const;

export const PortalPrescriptionsPage: React.FC = () => {
  const query = useQuery({ queryKey: ['portal', 'prescriptions'], queryFn: portalService.getPrescriptions });
  const prescriptions = query.data?.data ?? [];

  return (
    <div className="space-y-5">
      <PageTitle
        icon={Pill}
        title="Đơn thuốc của tôi"
        description="Lịch dùng thuốc theo chỉ định của bác sĩ. Không tự ý thay đổi liều dùng."
      />
      {query.isLoading ? (
        <Card>
          <LoadingRows />
        </Card>
      ) : query.isError ? (
        <Card>
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        </Card>
      ) : prescriptions.length === 0 ? (
        <Card>
          <EmptyState title="Chưa có đơn thuốc" />
        </Card>
      ) : (
        prescriptions.map((p) => (
          <Card key={p.id}>
            <CardHeader className="flex-row items-start justify-between space-y-0 border-b border-slate-100 pb-4">
              <div className="space-y-1">
                <p className="font-mono text-xs text-slate-400">{p.prescriptionCode}</p>
                <p className="font-bold text-slate-800">{p.diagnosis ?? 'Đơn thuốc'}</p>
                <p className="text-xs text-slate-500">
                  {p.doctorName} · {formatDate(p.createdAt)}
                </p>
              </div>
              <Badge variant={p.status === 'DISPENSED' ? 'success' : p.status === 'CANCELLED' ? 'secondary' : 'warning'}>
                {PRESCRIPTION_STATUS_LABELS[p.status] ?? p.status}
              </Badge>
            </CardHeader>
            <CardContent className="space-y-3 pt-4">
              <div className="overflow-x-auto rounded-lg border border-slate-200">
                <table className="w-full text-sm">
                  <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
                    <tr>
                      <th className="px-3 py-2">Thuốc</th>
                      {DOSE_COLUMNS.map((c) => (
                        <th key={c.key} className="px-3 py-2 text-center">
                          {c.label}
                        </th>
                      ))}
                      <th className="px-3 py-2">Cách dùng</th>
                      <th className="px-3 py-2 text-right">Số lượng</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {p.items.map((i, idx) => (
                      <tr key={i.id ?? idx}>
                        <td className="px-3 py-2">
                          <div className="font-semibold">{i.medicineName}</div>
                          {i.instructions && <div className="text-xs text-slate-500">{i.instructions}</div>}
                        </td>
                        {DOSE_COLUMNS.map((c) => (
                          <td key={c.key} className="px-3 py-2 text-center font-semibold text-teal-700">
                            {i[c.key] && i[c.key] !== '0' ? i[c.key] : '—'}
                          </td>
                        ))}
                        <td className="px-3 py-2 text-xs">
                          {USAGE_ROUTE_LABELS[i.usageRoute ?? ''] ?? i.usageRoute}
                          {i.usageTiming ? ` · ${i.usageTiming}` : ''}
                          {i.daysCount ? ` · ${i.daysCount} ngày` : ''}
                        </td>
                        <td className="px-3 py-2 text-right">
                          {i.quantity} {unitLabel(i.unit)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {p.advice && (
                <p className="rounded-lg bg-teal-50 p-3 text-sm text-teal-800">
                  <strong>Lời dặn của bác sĩ:</strong> {p.advice}
                </p>
              )}
            </CardContent>
          </Card>
        ))
      )}
    </div>
  );
};

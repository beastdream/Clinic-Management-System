import React from 'react';
import { useQuery } from '@tanstack/react-query';
import { ListOrdered, RefreshCw } from 'lucide-react';
import { receptionService } from '@/services/receptionService';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { ErrorState, LoadingRows } from '@/components/feedback/PageStates';
import { PRIORITY_LABELS, QUEUE_STATUS_LABELS, QueueItem } from '@/types/reception';
import { todayIso } from '@/lib/utils';

/** Hàng chờ khám hôm nay theo từng phòng; tự làm mới 15 giây/lần và ngay sau mỗi lần check-in. */
export const QueueBoard: React.FC = () => {
  const today = todayIso();
  const [showDone, setShowDone] = React.useState(false);
  const { data, isLoading, isError, error, refetch, isFetching, dataUpdatedAt } = useQuery({
    queryKey: ['reception', 'queue', today],
    queryFn: () => receptionService.getQueue(today),
    refetchInterval: 15000,
  });

  const items = data?.data ?? [];
  const visible = showDone ? items : items.filter((q) => q.status === 'WAITING' || q.status === 'CALLING' || q.status === 'IN_CONSULTATION');
  const byRoom = visible.reduce<Record<string, QueueItem[]>>((acc, q) => {
    const key = q.roomName ?? 'Chưa rõ phòng';
    (acc[key] ??= []).push(q);
    return acc;
  }, {});
  const waitingCount = items.filter((q) => q.status === 'WAITING').length;

  return (
    <Card className="border-slate-200 bg-white">
      <CardHeader className="pb-3 border-b border-slate-100">
        <div className="flex items-center justify-between gap-2">
          <div>
            <CardTitle className="text-sm font-bold text-slate-800 flex items-center gap-2">
              <ListOrdered className="h-4 w-4 text-teal-600" /> Hàng chờ khám hôm nay
            </CardTitle>
            <CardDescription className="text-xs">
              {waitingCount} người đang chờ • cập nhật lúc{' '}
              {dataUpdatedAt ? new Date(dataUpdatedAt).toLocaleTimeString('vi-VN') : '—'}
            </CardDescription>
          </div>
          <div className="flex items-center gap-2">
            <label className="flex items-center gap-1.5 text-xs text-slate-600">
              <input type="checkbox" checked={showDone} onChange={(e) => setShowDone(e.target.checked)} />
              Hiện cả đã khám
            </label>
            <Button size="sm" variant="outline" className="h-8 text-xs gap-1" onClick={() => refetch()} disabled={isFetching}>
              <RefreshCw className={`h-3.5 w-3.5 ${isFetching ? 'animate-spin' : ''}`} /> Làm mới
            </Button>
          </div>
        </div>
      </CardHeader>
      <CardContent className="p-0">
        {isError ? (
          <ErrorState error={error} onRetry={() => refetch()} fallback="Không tải được hàng chờ." />
        ) : isLoading ? (
          <LoadingRows rows={4} />
        ) : visible.length === 0 ? (
          <div className="py-10 text-center text-xs text-slate-400 italic">
            {items.length === 0 ? 'Chưa có bệnh nhân nào được cấp số hôm nay.' : 'Không còn bệnh nhân nào đang chờ.'}
          </div>
        ) : (
          <div className="divide-y divide-slate-100">
            {Object.entries(byRoom).map(([room, list]) => (
              <div key={room} className="p-3 space-y-2">
                <div className="text-xs font-bold text-slate-700">{room}</div>
                <ul className="space-y-1.5">
                  {list.map((q) => {
                    const status = QUEUE_STATUS_LABELS[q.status] ?? QUEUE_STATUS_LABELS.WAITING;
                    const priority = q.priority !== 'NORMAL';
                    return (
                      <li key={q.queueId} className="flex items-center justify-between gap-2 rounded-lg border border-slate-100 px-2.5 py-1.5">
                        <div className="flex items-center gap-2.5 min-w-0">
                          <span className="font-mono text-lg font-black text-teal-700 w-12 shrink-0">
                            {String(q.queueNumber).padStart(3, '0')}
                          </span>
                          <div className="min-w-0">
                            <div className="text-xs font-semibold text-slate-900 truncate">{q.patientName}</div>
                            <div className="text-[11px] text-slate-500 truncate">
                              {q.specialtyName}
                              {q.doctorName ? ` • ${q.doctorName}` : ''}
                              {q.appointmentType === 'WALK_IN' ? ' • Vãng lai' : ''}
                            </div>
                          </div>
                        </div>
                        <div className="flex items-center gap-1.5 shrink-0">
                          {priority && (
                            <Badge variant="outline" className="text-[10px] bg-amber-50 text-amber-700 border-amber-300">
                              {PRIORITY_LABELS[q.priority]}
                            </Badge>
                          )}
                          <Badge variant="outline" className={`text-[10px] ${status.className}`}>
                            {status.label}
                          </Badge>
                        </div>
                      </li>
                    );
                  })}
                </ul>
              </div>
            ))}
          </div>
        )}
      </CardContent>
    </Card>
  );
};

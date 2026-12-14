import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, BellRing, CalendarCheck, CalendarX, CheckCheck } from 'lucide-react';
import { portalService } from '@/services/portalService';
import { pageItems } from '@/services/pharmacyService';
import { Card } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { Alert } from '@/components/ui/Alert';
import { EmptyState, ErrorState, LoadingRows, PageTitle, Pagination } from '@/components/feedback/PageStates';
import { cn, formatDateTime } from '@/lib/utils';
import { getApiErrorMessage } from '@/services/authService';
import { NOTIFICATION_TYPE_LABELS, type PortalNotification } from '@/types/portal';

const TYPE_STYLE: Record<string, { icon: React.ElementType; tone: string }> = {
  APPOINTMENT_BOOKED: { icon: CalendarCheck, tone: 'bg-teal-50 text-teal-600' },
  APPOINTMENT_REMINDER: { icon: BellRing, tone: 'bg-amber-50 text-amber-600' },
  APPOINTMENT_CANCELLED: { icon: CalendarX, tone: 'bg-slate-100 text-slate-500' },
};

export const PortalNotificationsPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const params = { unreadOnly, page, size: 10 };

  const query = useQuery({
    queryKey: ['portal', 'notifications', params],
    queryFn: () => portalService.getNotifications(params),
    placeholderData: keepPreviousData,
  });
  const countQuery = useQuery({
    queryKey: ['portal', 'notifications', 'unread-count'],
    queryFn: portalService.getUnreadNotificationCount,
  });
  const unread = countQuery.data?.data?.unread ?? 0;
  const pageData = query.data?.data;
  const notifications = pageItems(pageData);

  const refresh = () => queryClient.invalidateQueries({ queryKey: ['portal', 'notifications'] });

  const markRead = useMutation({
    mutationFn: (id: string) => portalService.markNotificationRead(id),
    onSuccess: refresh,
  });
  const markAll = useMutation({
    mutationFn: portalService.markAllNotificationsRead,
    onSuccess: refresh,
  });
  const mutationError = markRead.error ?? markAll.error;

  return (
    <div className="space-y-5">
      <PageTitle
        icon={Bell}
        title="Thông báo"
        description="Xác nhận đặt lịch, nhắc lịch khám trước 24 giờ và thông báo hủy lịch. Nếu hồ sơ có email, thông báo cũng được gửi qua email."
        actions={
          <Button size="sm" variant="outline" className="gap-2" disabled={unread === 0 || markAll.isPending} onClick={() => markAll.mutate()}>
            <CheckCheck className="h-4 w-4" /> Đánh dấu tất cả đã đọc
          </Button>
        }
      />
      {mutationError && (
        <Alert variant="destructive">{getApiErrorMessage(mutationError, 'Không cập nhật được trạng thái thông báo.')}</Alert>
      )}
      <Card>
        <div className="flex flex-wrap items-center gap-2 border-b border-slate-100 p-4">
          {[
            { value: false, label: 'Tất cả' },
            { value: true, label: `Chưa đọc${unread > 0 ? ` (${unread})` : ''}` },
          ].map((f) => (
            <Button
              key={String(f.value)}
              size="sm"
              variant={unreadOnly === f.value ? 'default' : 'outline'}
              onClick={() => {
                setUnreadOnly(f.value);
                setPage(0);
              }}
            >
              {f.label}
            </Button>
          ))}
        </div>
        {query.isLoading ? (
          <LoadingRows />
        ) : query.isError ? (
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        ) : notifications.length === 0 ? (
          <EmptyState
            title={unreadOnly ? 'Không có thông báo chưa đọc' : 'Chưa có thông báo'}
            description="Khi bạn đặt lịch khám, hệ thống sẽ gửi xác nhận và nhắc lịch trước giờ khám 24 giờ."
          />
        ) : (
          <ul className="divide-y divide-slate-100">
            {notifications.map((n) => (
              <NotificationRow key={n.id} notification={n} onMarkRead={() => markRead.mutate(n.id)} pending={markRead.isPending} />
            ))}
          </ul>
        )}
        {pageData && (
          <Pagination page={page} totalPages={pageData.totalPages} totalElements={pageData.totalElements} onChange={setPage} />
        )}
      </Card>
    </div>
  );
};

function NotificationRow({ notification: n, onMarkRead, pending }: {
  notification: PortalNotification;
  onMarkRead: () => void;
  pending: boolean;
}) {
  const style = TYPE_STYLE[n.type] ?? { icon: Bell, tone: 'bg-slate-100 text-slate-500' };
  const Icon = style.icon;
  return (
    <li className={cn('flex gap-4 px-5 py-4', !n.read && 'bg-teal-50/40')}>
      <div className={cn('h-fit rounded-xl p-2', style.tone)}>
        <Icon className="h-5 w-5" />
      </div>
      <div className="min-w-0 flex-1 space-y-1">
        <div className="flex flex-wrap items-center gap-2">
          <p className={cn('text-sm', n.read ? 'font-medium text-slate-700' : 'font-bold text-slate-900')}>{n.title}</p>
          <Badge variant={n.type === 'APPOINTMENT_REMINDER' ? 'warning' : n.type === 'APPOINTMENT_CANCELLED' ? 'secondary' : 'info'}>
            {NOTIFICATION_TYPE_LABELS[n.type] ?? n.type}
          </Badge>
          {!n.read && <span className="h-2 w-2 rounded-full bg-teal-500" aria-label="Chưa đọc" />}
        </div>
        <p className="text-sm text-slate-600">{n.message}</p>
        <div className="flex flex-wrap items-center gap-3 pt-1 text-xs text-slate-400">
          <span>{formatDateTime(n.createdAt)}</span>
          {n.appointmentId && n.type !== 'APPOINTMENT_CANCELLED' && (
            <Link to="/portal/appointments" className="font-semibold text-teal-700 hover:underline">
              Xem lịch hẹn
            </Link>
          )}
          {!n.read && (
            <button type="button" className="font-semibold text-slate-500 hover:text-teal-700" disabled={pending} onClick={onMarkRead}>
              Đánh dấu đã đọc
            </button>
          )}
        </div>
      </div>
    </li>
  );
}

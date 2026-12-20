import React, { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  Bell,
  CheckCheck,
  CheckCircle2,
  Info,
  XCircle,
} from 'lucide-react';
import { notificationService, UserNotificationItem } from '@/services/notificationService';
import { formatDateTime } from '@/lib/utils';

function severityIcon(severity: UserNotificationItem['severity']) {
  switch (severity) {
    case 'SUCCESS':
      return <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />;
    case 'ERROR':
      return <XCircle className="h-4 w-4 shrink-0 text-rose-600" />;
    case 'WARNING':
      return <AlertTriangle className="h-4 w-4 shrink-0 text-amber-500" />;
    default:
      return <Info className="h-4 w-4 shrink-0 text-teal-600" />;
  }
}

export const NotificationBell: React.FC = () => {
  const [open, setOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const unreadQuery = useQuery({
    queryKey: ['user-notifications', 'unread-count'],
    queryFn: notificationService.getUnreadCount,
    refetchInterval: 15000,
    staleTime: 10000,
    retry: 1,
  });

  const listQuery = useQuery({
    queryKey: ['user-notifications', 'list'],
    queryFn: () => notificationService.getNotifications(0, 15),
    enabled: open,
    refetchInterval: open ? 15000 : false,
  });

  const markReadMutation = useMutation({
    mutationFn: (id: string) => notificationService.markAsRead(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['user-notifications'] });
    },
  });

  const markAllMutation = useMutation({
    mutationFn: () => notificationService.markAllAsRead(),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['user-notifications'] });
    },
  });

  useEffect(() => {
    if (!open) return;
    const handleClickOutside = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false);
    };
    document.addEventListener('mousedown', handleClickOutside);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [open]);

  const unreadCount = unreadQuery.data?.data?.unreadCount ?? 0;
  const items = listQuery.data?.data?.items ?? [];

  const handleToggle = () => {
    const next = !open;
    setOpen(next);
    if (next) {
      queryClient.invalidateQueries({ queryKey: ['user-notifications'] });
    }
  };

  const handleItemClick = (item: UserNotificationItem) => {
    if (!item.read) {
      markReadMutation.mutate(item.id);
    }
    setOpen(false);
    if (item.actionUrl) {
      navigate(item.actionUrl);
    }
  };

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        onClick={handleToggle}
        title="Thông báo tài khoản"
        aria-label="Thông báo tài khoản"
        className="relative flex h-9 w-9 items-center justify-center rounded-lg border border-slate-200 bg-white text-slate-600 hover:border-teal-300 hover:bg-teal-50/60 hover:text-teal-700 transition-colors"
      >
        <Bell className="h-4 w-4" />
        {unreadCount > 0 && (
          <span className="absolute -right-1 -top-1 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-rose-600 px-1 text-[10px] font-bold leading-none text-white shadow-sm ring-2 ring-white">
            {unreadCount > 9 ? '9+' : unreadCount}
          </span>
        )}
      </button>

      {open && (
        <div className="absolute right-0 mt-2 w-80 sm:w-96 origin-top-right rounded-xl border border-slate-200 bg-white shadow-xl ring-1 ring-black/5 z-50 overflow-hidden animate-in fade-in duration-150">
          {/* Header */}
          <div className="flex items-center justify-between border-b border-slate-100 bg-slate-50/80 px-4 py-3">
            <div className="flex items-center gap-2">
              <Bell className="h-4 w-4 text-teal-600" />
              <span className="text-sm font-bold text-slate-800">Thông báo</span>
              {unreadCount > 0 && (
                <span className="rounded-full bg-rose-100 px-2 py-0.5 text-[10px] font-bold text-rose-700">
                  {unreadCount} mới
                </span>
              )}
            </div>
            {unreadCount > 0 && (
              <button
                type="button"
                onClick={() => markAllMutation.mutate()}
                disabled={markAllMutation.isPending}
                className="flex items-center gap-1 text-[11px] font-semibold text-teal-700 hover:text-teal-900 disabled:opacity-50"
              >
                <CheckCheck className="h-3.5 w-3.5" />
                Đọc tất cả
              </button>
            )}
          </div>

          {/* Body */}
          <div className="max-h-96 overflow-y-auto divide-y divide-slate-100">
            {listQuery.isLoading ? (
              <div className="space-y-2 p-4">
                <div className="h-12 animate-pulse rounded-lg bg-slate-100" />
                <div className="h-12 animate-pulse rounded-lg bg-slate-100" />
              </div>
            ) : items.length === 0 ? (
              <div className="px-4 py-10 text-center">
                <Bell className="mx-auto mb-2 h-7 w-7 text-slate-300" />
                <p className="text-xs font-semibold text-slate-600">Chưa có thông báo nào</p>
                <p className="mt-1 text-[11px] text-slate-400">
                  Mọi cập nhật về đơn nghỉ phép, phân quyền và hoạt động tài khoản sẽ xuất hiện tại đây.
                </p>
              </div>
            ) : (
              items.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => handleItemClick(item)}
                  className={`flex w-full items-start gap-3 px-4 py-3 text-left transition-colors hover:bg-slate-50 ${
                    item.read ? 'bg-white' : 'bg-teal-50/40'
                  }`}
                >
                  <div className="mt-0.5">{severityIcon(item.severity)}</div>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center justify-between gap-2">
                      <p
                        className={`truncate text-xs ${
                          item.read ? 'font-medium text-slate-700' : 'font-bold text-slate-900'
                        }`}
                      >
                        {item.title}
                      </p>
                      {!item.read && (
                        <span className="h-2 w-2 shrink-0 rounded-full bg-teal-600" />
                      )}
                    </div>
                    <p className="mt-0.5 text-[11px] leading-relaxed text-slate-600 line-clamp-3">
                      {item.message}
                    </p>
                    <p className="mt-1 text-[10px] text-slate-400">
                      {formatDateTime(item.createdAt)}
                    </p>
                  </div>
                </button>
              ))
            )}
          </div>
        </div>
      )}
    </div>
  );
};

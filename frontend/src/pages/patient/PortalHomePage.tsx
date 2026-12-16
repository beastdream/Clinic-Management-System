import React from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { BellRing, CalendarCheck, CalendarPlus, ClipboardList, HeartPulse, Pill, Receipt } from 'lucide-react';
import { portalService } from '@/services/portalService';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Alert } from '@/components/ui/Alert';
import { Skeleton } from '@/components/ui/LoadingSkeleton';
import { ErrorState } from '@/components/feedback/PageStates';
import { formatDate, formatVND } from '@/lib/utils';
import { APPOINTMENT_STATUS_LABELS } from '@/types/portal';

export const PortalHomePage: React.FC = () => {
  const query = useQuery({ queryKey: ['portal', 'summary'], queryFn: portalService.getSummary });
  const summary = query.data?.data;
  const unreadQuery = useQuery({
    queryKey: ['portal', 'notifications', 'unread-count'],
    queryFn: portalService.getUnreadNotificationCount,
  });
  const unread = unreadQuery.data?.data?.unread ?? 0;

  const tiles = summary
    ? [
        { label: 'Lịch hẹn sắp tới', value: String(summary.upcomingAppointments), icon: CalendarCheck, href: '/portal/appointments', tone: 'bg-teal-50 text-teal-600' },
        { label: 'Lần khám đã hoàn tất', value: String(summary.completedEncounters), icon: ClipboardList, href: '/portal/records', tone: 'bg-sky-50 text-sky-600' },
        { label: 'Đơn thuốc chưa nhận', value: String(summary.activePrescriptions), icon: Pill, href: '/portal/prescriptions', tone: 'bg-emerald-50 text-emerald-600' },
        { label: 'Hóa đơn chưa thanh toán', value: summary.unpaidInvoices > 0 ? formatVND(summary.unpaidAmount) : '0', icon: Receipt, href: '/portal/invoices', tone: 'bg-amber-50 text-amber-600' },
      ]
    : [];

  return (
    <div className="space-y-6">
      <div className="relative overflow-hidden rounded-2xl bg-gradient-to-r from-teal-700 via-teal-600 to-sky-700 p-6 text-white shadow-lg md:p-8">
        <div className="relative z-10 space-y-2">
          <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-teal-100">
            <HeartPulse className="h-4 w-4" /> Cổng thông tin bệnh nhân
          </div>
          {query.isLoading ? (
            <Skeleton className="h-8 w-64 bg-white/20" />
          ) : (
            <h1 className="text-2xl font-extrabold tracking-tight md:text-3xl">
              Xin chào, {summary?.profile.fullName ?? 'Quý khách'}
            </h1>
          )}
          {summary && <p className="text-sm text-teal-50">Mã bệnh nhân: <strong>{summary.profile.patientCode}</strong></p>}
          <Link to="/portal/appointments?book=1">
            <Button variant="secondary" size="sm" className="mt-2 gap-2">
              <CalendarPlus className="h-4 w-4" /> Đặt lịch khám
            </Button>
          </Link>
        </div>
        <div className="pointer-events-none absolute -bottom-12 -right-12 h-64 w-64 rounded-full bg-white/10" />
      </div>

      {unread > 0 && (
        <Link
          to="/portal/notifications"
          className="flex items-center gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800 hover:border-amber-300"
        >
          <BellRing className="h-5 w-5 shrink-0" />
          <span>
            Bạn có <strong>{unread}</strong> thông báo chưa đọc (xác nhận / nhắc lịch khám). Bấm để xem chi tiết.
          </span>
        </Link>
      )}

      {query.isError && <ErrorState error={query.error} onRetry={() => query.refetch()} fallback="Không tải được thông tin của bạn." />}

      {query.isLoading ? (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <Skeleton key={i} className="h-24 rounded-xl" />
          ))}
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
          {tiles.map((t) => {
            const Icon = t.icon;
            return (
              <Link key={t.label} to={t.href}>
                <Card className="h-full p-4 hover:border-teal-300">
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-semibold text-slate-500">{t.label}</span>
                    <div className={`rounded-xl p-2 ${t.tone}`}>
                      <Icon className="h-4 w-4" />
                    </div>
                  </div>
                  <div className="mt-2 text-xl font-extrabold text-slate-900">{t.value}</div>
                </Card>
              </Link>
            );
          })}
        </div>
      )}

      {summary && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
          <Card>
            <CardHeader>
              <CardTitle className="text-base">Lịch hẹn gần nhất</CardTitle>
            </CardHeader>
            <CardContent>
              {summary.nextAppointment ? (
                <div className="space-y-1 text-sm">
                  <p className="text-lg font-bold text-teal-700">
                    {summary.nextAppointment.appointmentTime?.slice(0, 5)} · {formatDate(summary.nextAppointment.appointmentDate)}
                  </p>
                  <p>Chuyên khoa: <strong>{summary.nextAppointment.specialtyName ?? '—'}</strong></p>
                  <p>Bác sĩ: <strong>{summary.nextAppointment.doctorName ?? 'Phòng khám phân công'}</strong></p>
                  {summary.nextAppointment.roomName && <p>Phòng: {summary.nextAppointment.roomName}</p>}
                  <p className="text-xs text-slate-500">
                    Trạng thái: {APPOINTMENT_STATUS_LABELS[summary.nextAppointment.status] ?? summary.nextAppointment.status} · Vui lòng đến trước giờ hẹn 15 phút
                  </p>
                </div>
              ) : (
                <p className="text-sm text-slate-500">Bạn chưa có lịch hẹn nào sắp tới.</p>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle className="text-base">Thông tin y tế cần lưu ý</CardTitle>
            </CardHeader>
            <CardContent className="space-y-3 text-sm">
              {summary.profile.allergies ? (
                <Alert variant="warning" title="Tiền sử dị ứng">
                  {summary.profile.allergies}
                </Alert>
              ) : (
                <p className="text-slate-500">Chưa ghi nhận dị ứng thuốc.</p>
              )}
              {summary.profile.bloodType && (
                <p>Nhóm máu: <strong>{summary.profile.bloodType}</strong></p>
              )}
              <p className="text-xs text-slate-400">
                Thông tin dị ứng và tiền sử do nhân viên y tế cập nhật. Nếu có thay đổi, vui lòng báo bác sĩ khi khám.
              </p>
            </CardContent>
          </Card>
        </div>
      )}
    </div>
  );
};

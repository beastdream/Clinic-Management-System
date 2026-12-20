import React, { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarCheck, CalendarPlus, XCircle } from 'lucide-react';
import { portalService } from '@/services/portalService';
import { clinicService } from '@/services/clinicService';
import { getApiErrorMessage } from '@/services/authService';
import type { AppointmentItem } from '@/services/appointmentService';
import { Card } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { Alert } from '@/components/ui/Alert';
import { Modal } from '@/components/ui/Modal';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { EmptyState, ErrorState, LoadingRows, PageTitle } from '@/components/feedback/PageStates';
import { cn, formatDate } from '@/lib/utils';
import {
  APPOINTMENT_STATUS_LABELS,
  BOOKING_SLOTS,
  BookAppointmentValues,
  bookAppointmentSchema,
  CancelAppointmentValues,
  cancelAppointmentSchema,
} from '@/types/portal';

const CANCELLABLE = ['PENDING', 'CONFIRMED'];

const statusVariant = (status: string) =>
  status === 'COMPLETED' ? 'success' : status === 'CANCELLED' || status === 'NO_SHOW' ? 'secondary' : status === 'CHECKED_IN' || status === 'IN_PROGRESS' ? 'info' : 'default';

const appointmentStart = (a: AppointmentItem) => new Date(`${a.appointmentDate}T${a.appointmentTime}`);

export const PortalAppointmentsPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [searchParams, setSearchParams] = useSearchParams();
  const booking = searchParams.get('book') === '1';
  const [cancelling, setCancelling] = useState<AppointmentItem | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const query = useQuery({ queryKey: ['portal', 'appointments'], queryFn: portalService.getAppointments });
  const appointments = query.data?.data ?? [];
  const now = new Date();
  const upcoming = appointments
    .filter((a) => ['PENDING', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS'].includes(a.status))
    .sort((a, b) => appointmentStart(a).getTime() - appointmentStart(b).getTime());
  const history = appointments.filter((a) => !upcoming.includes(a));

  const onChanged = (text: string) => {
    setMessage(text);
    queryClient.invalidateQueries({ queryKey: ['portal'] });
  };

  const renderList = (list: AppointmentItem[], emptyTitle: string) =>
    list.length === 0 ? (
      <EmptyState title={emptyTitle} />
    ) : (
      <ul className="divide-y divide-slate-100">
        {list.map((a) => {
          const canCancel = CANCELLABLE.includes(a.status) && appointmentStart(a).getTime() - now.getTime() >= 2 * 3600 * 1000;
          return (
            <li key={a.id} className="flex flex-col gap-3 px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex gap-4">
                <div className="w-20 shrink-0 rounded-lg bg-teal-50 py-2 text-center text-teal-700">
                  <div className="text-lg font-extrabold">{a.appointmentTime?.slice(0, 5)}</div>
                  <div className="text-[11px]">{formatDate(a.appointmentDate)}</div>
                </div>
                <div className="space-y-0.5 text-sm">
                  <p className="font-semibold text-slate-800">{a.specialtyName ?? 'Khám bệnh'}</p>
                  <p className="text-xs text-slate-500">
                    {a.doctorName ? a.doctorName : 'Phòng khám phân công bác sĩ'}
                    {a.roomName ? ` · ${a.roomName}` : ''}
                  </p>
                  {a.reason && <p className="text-xs text-slate-500">Lý do: {a.reason}</p>}
                  {a.cancellationReason && <p className="text-xs text-rose-600">{a.cancellationReason}</p>}
                  <p className="font-mono text-[11px] text-slate-400">{a.appointmentCode}</p>
                </div>
              </div>
              <div className="flex items-center gap-2">
                <Badge variant={statusVariant(a.status)}>{APPOINTMENT_STATUS_LABELS[a.status] ?? a.status}</Badge>
                {canCancel && (
                  <Button size="sm" variant="outline" className="gap-1 text-rose-600" onClick={() => setCancelling(a)}>
                    <XCircle className="h-4 w-4" /> Hủy lịch
                  </Button>
                )}
              </div>
            </li>
          );
        })}
      </ul>
    );

  return (
    <div className="space-y-5">
      <PageTitle
        icon={CalendarCheck}
        title="Lịch hẹn của tôi"
        description="Đặt lịch khám trực tuyến. Có thể hủy lịch trước giờ hẹn ít nhất 2 giờ."
        actions={
          <Button className="gap-2" onClick={() => setSearchParams({ book: '1' })}>
            <CalendarPlus className="h-4 w-4" /> Đặt lịch khám
          </Button>
        }
      />
      {message && (
        <Alert variant="success" onClick={() => setMessage(null)} className="cursor-pointer">
          {message}
        </Alert>
      )}

      {query.isLoading ? (
        <Card>
          <LoadingRows />
        </Card>
      ) : query.isError ? (
        <Card>
          <ErrorState error={query.error} onRetry={() => query.refetch()} />
        </Card>
      ) : (
        <>
          <Card>
            <div className="border-b border-slate-100 px-5 py-3 text-sm font-bold text-slate-700">Sắp tới ({upcoming.length})</div>
            {renderList(upcoming, 'Bạn chưa có lịch hẹn nào sắp tới')}
          </Card>
          <Card>
            <div className="border-b border-slate-100 px-5 py-3 text-sm font-bold text-slate-700">Lịch sử</div>
            {renderList(history, 'Chưa có lịch sử lịch hẹn')}
          </Card>
        </>
      )}

      {booking && (
        <BookAppointmentModal
          onClose={() => setSearchParams({})}
          onBooked={(text) => {
            setSearchParams({});
            onChanged(text);
          }}
        />
      )}
      {cancelling && (
        <CancelAppointmentModal
          appointment={cancelling}
          onClose={() => setCancelling(null)}
          onCancelled={(text) => {
            setCancelling(null);
            onChanged(text);
          }}
        />
      )}
    </div>
  );
};

function nextWorkingBookingDate(todayIsoStr: string): string {
  const minToday = new Date(Date.now() + 3600 * 1000);
  const hasSlotToday = BOOKING_SLOTS.some((s) => new Date(`${todayIsoStr}T${s}`) > minToday);
  const base = new Date(`${todayIsoStr}T12:00:00+07:00`);
  if (!hasSlotToday) {
    base.setDate(base.getDate() + 1);
  }
  while (base.getDay() === 0) {
    base.setDate(base.getDate() + 1);
  }
  return base.toLocaleDateString('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' });
}

function isSundayIso(dateStr: string): boolean {
  if (!dateStr) return false;
  return new Date(`${dateStr}T12:00:00+07:00`).getDay() === 0;
}

function BookAppointmentModal({ onClose, onBooked }: { onClose: () => void; onBooked: (message: string) => void }) {
  const today = new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' });
  const defaultBookingDate = nextWorkingBookingDate(today);
  const maxDate = new Date(Date.now() + 60 * 24 * 3600 * 1000).toLocaleDateString('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' });

  const {
    register,
    control,
    setValue,
    handleSubmit,
    formState: { errors },
  } = useForm<BookAppointmentValues>({
    resolver: zodResolver(bookAppointmentSchema),
    defaultValues: { specialtyId: '', doctorId: '', appointmentDate: defaultBookingDate, appointmentTime: '', reason: '' },
  });
  const specialtyId = useWatch({ control, name: 'specialtyId' });
  const appointmentDate = useWatch({ control, name: 'appointmentDate' });
  const appointmentTime = useWatch({ control, name: 'appointmentTime' });

  const specialtiesQuery = useQuery({ queryKey: ['specialties'], queryFn: clinicService.getSpecialties });
  const doctorsQuery = useQuery({
    queryKey: ['doctors', specialtyId],
    queryFn: () => clinicService.getDoctors(specialtyId),
    enabled: !!specialtyId,
  });

  // Khung giờ hôm nay phải sau thời điểm hiện tại ít nhất 1 giờ; phòng khám nghỉ Chủ nhật
  const selectedSunday = isSundayIso(appointmentDate);
  const minToday = new Date(Date.now() + 3600 * 1000);
  const slots = selectedSunday
    ? []
    : BOOKING_SLOTS.filter((s) => appointmentDate !== today || new Date(`${today}T${s}`) > minToday);

  const mutation = useMutation({
    mutationFn: (v: BookAppointmentValues) =>
      portalService.bookAppointment({
        specialtyId: v.specialtyId,
        doctorId: v.doctorId || undefined,
        appointmentDate: v.appointmentDate,
        appointmentTime: v.appointmentTime,
        reason: v.reason,
      }),
    onSuccess: (res) => onBooked(`${res.message}: ${res.data.appointmentTime?.slice(0, 5)} ngày ${formatDate(res.data.appointmentDate)}`),
  });
  const submit = handleSubmit((v) => mutation.mutate(v));

  return (
    <Modal
      open
      size="lg"
      onClose={onClose}
      title="Đặt lịch khám trực tuyến"
      description="Giờ làm việc 07:00 - 16:30, từ Thứ Hai đến Thứ Bảy. Đặt trước tối đa 60 ngày."
      footer={
        <>
          <Button variant="outline" onClick={onClose}>
            Hủy
          </Button>
          <Button isLoading={mutation.isPending} onClick={submit}>
            Xác nhận đặt lịch
          </Button>
        </>
      }
    >
      <form className="space-y-4" onSubmit={submit}>
        {mutation.isError && <Alert variant="destructive">{getApiErrorMessage(mutation.error, 'Không đặt được lịch khám.')}</Alert>}
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <FormField label="1. Chuyên khoa" htmlFor="specialtyId" required error={errors.specialtyId?.message}>
            <select
              id="specialtyId"
              {...register('specialtyId', { onChange: () => setValue('doctorId', '') })}
              className={inputClassName(!!errors.specialtyId)}
            >
              <option value="">-- Chọn chuyên khoa --</option>
              {(specialtiesQuery.data?.data ?? []).map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </select>
          </FormField>
          <FormField label="2. Bác sĩ" htmlFor="doctorId" hint="Bỏ trống để phòng khám tự phân công">
            <select id="doctorId" {...register('doctorId')} disabled={!specialtyId} className={inputClassName()}>
              <option value="">Phòng khám phân công</option>
              {(doctorsQuery.data?.data ?? []).map((d) => (
                <option key={d.id} value={d.id}>
                  {d.fullName}
                  {d.qualification ? ` (${d.qualification})` : ''}
                </option>
              ))}
            </select>
          </FormField>
          <FormField label="3. Ngày khám" htmlFor="appointmentDate" required error={errors.appointmentDate?.message}>
            <input
              id="appointmentDate"
              type="date"
              min={today}
              max={maxDate}
              {...register('appointmentDate', { onChange: () => setValue('appointmentTime', '') })}
              className={inputClassName(!!errors.appointmentDate)}
            />
          </FormField>
        </div>

        <FormField label="4. Giờ khám" htmlFor="appointmentTime" required error={errors.appointmentTime?.message}>
          {!appointmentDate ? (
            <p className="text-xs text-slate-500">Chọn ngày khám trước.</p>
          ) : selectedSunday ? (
            <p className="text-xs text-amber-700">
              Phòng khám nghỉ Chủ nhật. Vui lòng chọn ngày từ Thứ Hai đến Thứ Bảy.
            </p>
          ) : slots.length === 0 ? (
            <p className="text-xs text-amber-700">Đã hết khung giờ trong ngày, vui lòng chọn ngày khác.</p>
          ) : (
            <div className="flex flex-wrap gap-2">
              {slots.map((s) => (
                <button
                  type="button"
                  key={s}
                  onClick={() => setValue('appointmentTime', s, { shouldValidate: true })}
                  className={cn(
                    'rounded-md border px-3 py-1.5 text-xs font-semibold transition-colors',
                    appointmentTime === s
                      ? 'border-teal-600 bg-teal-600 text-white'
                      : 'border-slate-300 bg-white text-slate-700 hover:border-teal-400'
                  )}
                >
                  {s}
                </button>
              ))}
            </div>
          )}
        </FormField>

        <FormField label="5. Lý do khám / Triệu chứng" htmlFor="reason" required error={errors.reason?.message}>
          <textarea
            id="reason"
            rows={3}
            {...register('reason')}
            placeholder="VD: Ho, sốt nhẹ 3 ngày nay"
            className={`${inputClassName(!!errors.reason)} h-auto py-2`}
          />
        </FormField>
      </form>
    </Modal>
  );
}

function CancelAppointmentModal({ appointment, onClose, onCancelled }: {
  appointment: AppointmentItem;
  onClose: () => void;
  onCancelled: (message: string) => void;
}) {
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<CancelAppointmentValues>({ resolver: zodResolver(cancelAppointmentSchema), defaultValues: { reason: '' } });
  const mutation = useMutation({
    mutationFn: (v: CancelAppointmentValues) => portalService.cancelAppointment(appointment.id, v.reason),
    onSuccess: (res) => onCancelled(res.message),
  });
  const submit = handleSubmit((v) => mutation.mutate(v));

  return (
    <Modal
      open
      onClose={onClose}
      title="Hủy lịch hẹn"
      description={`${appointment.appointmentTime?.slice(0, 5)} ngày ${formatDate(appointment.appointmentDate)} · ${appointment.specialtyName ?? ''}`}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>
            Giữ lịch
          </Button>
          <Button variant="destructive" isLoading={mutation.isPending} onClick={submit}>
            Xác nhận hủy
          </Button>
        </>
      }
    >
      <form className="space-y-3" onSubmit={submit}>
        {mutation.isError && <Alert variant="destructive">{getApiErrorMessage(mutation.error, 'Không hủy được lịch hẹn.')}</Alert>}
        <FormField label="Lý do hủy" htmlFor="reason" required error={errors.reason?.message}>
          <input id="reason" {...register('reason')} className={inputClassName(!!errors.reason)} />
        </FormField>
      </form>
    </Modal>
  );
}

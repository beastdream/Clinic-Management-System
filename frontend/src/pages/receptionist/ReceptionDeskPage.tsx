import React from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  CalendarClock,
  ClipboardPlus,
  IdCard,
  LogIn,
  Phone,
  Search,
  UserPlus,
  UserRoundCheck,
  X,
} from 'lucide-react';
import { receptionService } from '@/services/receptionService';
import { appointmentService, AppointmentItem } from '@/services/appointmentService';
import { clinicService } from '@/services/clinicService';
import { getApiErrorMessage } from '@/services/authService';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { ErrorState, LoadingRows, PageTitle } from '@/components/feedback/PageStates';
import {
  PRIORITY_OPTIONS,
  QueuePriority,
  ReceptionPatient,
  WalkInForm,
  walkInSchema,
} from '@/types/reception';
import { ageFromDob, formatDate, todayIso } from '@/lib/utils';
import { RegisterPatientModal } from './components/RegisterPatientModal';
import { QueueTicketData, QueueTicketModal } from './components/QueueTicketModal';
import { QueueBoard } from './components/QueueBoard';

const GENDER_LABELS: Record<string, string> = { MALE: 'Nam', FEMALE: 'Nữ', OTHER: 'Khác' };

const APPOINTMENT_STATUS: Record<string, { label: string; className: string }> = {
  PENDING: { label: 'Chờ xác nhận', className: 'bg-slate-100 text-slate-700 border-slate-200' },
  CONFIRMED: { label: 'Đã xác nhận', className: 'bg-sky-50 text-sky-700 border-sky-200' },
  CHECKED_IN: { label: 'Đã tiếp đón', className: 'bg-amber-50 text-amber-700 border-amber-200' },
  IN_PROGRESS: { label: 'Đang khám', className: 'bg-indigo-50 text-indigo-700 border-indigo-200' },
  COMPLETED: { label: 'Hoàn thành', className: 'bg-emerald-50 text-emerald-700 border-emerald-200' },
  CANCELLED: { label: 'Đã hủy', className: 'bg-rose-50 text-rose-700 border-rose-200' },
};

function useDebounced<T>(value: T, delay = 350): T {
  const [debounced, setDebounced] = React.useState(value);
  React.useEffect(() => {
    const t = setTimeout(() => setDebounced(value), delay);
    return () => clearTimeout(t);
  }, [value, delay]);
  return debounced;
}

/** Chuyển kết quả check-in / tiếp nhận thành dữ liệu phiếu số thứ tự. */
function toTicket(apt: AppointmentItem, patient: ReceptionPatient): QueueTicketData {
  return {
    queueNumber: apt.queueNumber ?? 0,
    priority: apt.queuePriority,
    patientName: patient.fullName,
    patientCode: patient.patientCode,
    roomName: apt.roomName,
    specialtyName: apt.specialtyName,
    doctorName: apt.doctorName,
    appointmentCode: apt.appointmentCode,
  };
}

export const ReceptionDeskPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [keyword, setKeyword] = React.useState('');
  const debouncedKeyword = useDebounced(keyword.trim());
  const [selected, setSelected] = React.useState<ReceptionPatient | null>(null);
  const [registerOpen, setRegisterOpen] = React.useState(false);
  const [ticket, setTicket] = React.useState<QueueTicketData | null>(null);

  const searchQuery = useQuery({
    queryKey: ['reception', 'patients', debouncedKeyword],
    queryFn: () => receptionService.searchPatients(debouncedKeyword),
    enabled: debouncedKeyword.length >= 2,
    staleTime: 10000,
  });
  const results = searchQuery.data?.data ?? [];

  const onQueueChanged = (apt: AppointmentItem, patient: ReceptionPatient) => {
    queryClient.invalidateQueries({ queryKey: ['reception', 'queue'] });
    queryClient.invalidateQueries({ queryKey: ['appointments'] });
    queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    setTicket(toTicket(apt, patient));
  };

  return (
    <div className="space-y-5 animate-in fade-in duration-200">
      <PageTitle
        icon={UserRoundCheck}
        title="Tiếp đón tại quầy"
        description="Tra cứu hoặc tạo hồ sơ bệnh nhân, check-in lịch hẹn, tiếp nhận vãng lai và cấp số thứ tự."
        actions={
          <Button onClick={() => setRegisterOpen(true)} className="gap-1.5">
            <UserPlus className="h-4 w-4" /> Bệnh nhân mới
          </Button>
        }
      />

      <div className="grid grid-cols-1 gap-5 xl:grid-cols-5">
        <div className="space-y-5 xl:col-span-3">
          {/* 1. Tra cứu bệnh nhân */}
          <Card className="border-slate-200 bg-white">
            <CardHeader className="pb-3 border-b border-slate-100">
              <CardTitle className="text-sm font-bold text-slate-800 flex items-center gap-2">
                <Search className="h-4 w-4 text-teal-600" /> 1. Tra cứu bệnh nhân
              </CardTitle>
              <CardDescription className="text-xs">Nhập họ tên, số điện thoại, số CCCD hoặc mã bệnh nhân (BN-...).</CardDescription>
            </CardHeader>
            <CardContent className="p-4 space-y-3">
              <div className="relative">
                <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <input
                  autoFocus
                  value={keyword}
                  onChange={(e) => setKeyword(e.target.value)}
                  placeholder="VD: 0912345678, 079203001234, Nguyễn Văn An..."
                  className={`${inputClassName()} pl-9`}
                  aria-label="Từ khóa tra cứu bệnh nhân"
                />
              </div>

              {debouncedKeyword.length < 2 ? (
                <p className="text-xs text-slate-400">Nhập ít nhất 2 ký tự để tra cứu.</p>
              ) : searchQuery.isError ? (
                <ErrorState error={searchQuery.error} onRetry={() => searchQuery.refetch()} fallback="Không tra cứu được bệnh nhân." />
              ) : searchQuery.isLoading ? (
                <LoadingRows rows={3} />
              ) : results.length === 0 ? (
                <div className="flex flex-col items-center gap-2 rounded-lg border border-dashed border-slate-200 py-6 text-center">
                  <p className="text-sm text-slate-600">Không tìm thấy bệnh nhân phù hợp với “{debouncedKeyword}”.</p>
                  <Button size="sm" onClick={() => setRegisterOpen(true)} className="gap-1.5">
                    <UserPlus className="h-4 w-4" /> Tạo hồ sơ mới
                  </Button>
                </div>
              ) : (
                <ul className="max-h-72 divide-y divide-slate-100 overflow-y-auto rounded-lg border border-slate-100">
                  {results.map((p) => {
                    const active = selected?.id === p.id;
                    const age = ageFromDob(p.dateOfBirth);
                    return (
                      <li key={p.id}>
                        <button
                          type="button"
                          onClick={() => setSelected(p)}
                          className={`flex w-full items-center justify-between gap-3 px-3 py-2 text-left transition-colors ${
                            active ? 'bg-teal-50' : 'hover:bg-slate-50'
                          }`}
                        >
                          <div className="min-w-0">
                            <div className="text-sm font-semibold text-slate-900 truncate">{p.fullName}</div>
                            <div className="text-[11px] text-slate-500 truncate">
                              {p.patientCode} • {GENDER_LABELS[p.gender] ?? p.gender}
                              {age !== null ? ` • ${age} tuổi` : ''} • {p.phone}
                              {p.identityCardNo ? ` • CCCD ${p.identityCardNo}` : ''}
                            </div>
                          </div>
                          <span className={`text-xs font-semibold ${active ? 'text-teal-700' : 'text-slate-400'}`}>
                            {active ? 'Đang chọn' : 'Chọn'}
                          </span>
                        </button>
                      </li>
                    );
                  })}
                </ul>
              )}
            </CardContent>
          </Card>

          {/* 2. Tiếp nhận bệnh nhân đã chọn */}
          {selected ? (
            <SelectedPatientPanel
              patient={selected}
              onClear={() => setSelected(null)}
              onQueued={(apt) => onQueueChanged(apt, selected)}
            />
          ) : (
            <div className="rounded-xl border border-dashed border-slate-200 bg-white p-6 text-center text-sm text-slate-500">
              Chọn một bệnh nhân ở bước 1 (hoặc tạo hồ sơ mới) để check-in và cấp số thứ tự.
            </div>
          )}
        </div>

        {/* 3. Hàng chờ */}
        <div className="xl:col-span-2">
          <QueueBoard />
        </div>
      </div>

      <RegisterPatientModal
        open={registerOpen}
        initialKeyword={keyword}
        onClose={() => setRegisterOpen(false)}
        onCreated={(p) => {
          setSelected(p);
          setKeyword(p.patientCode);
          queryClient.invalidateQueries({ queryKey: ['reception', 'patients'] });
        }}
      />
      <QueueTicketModal ticket={ticket} onClose={() => setTicket(null)} />
    </div>
  );
};

/** Bước 2: thông tin bệnh nhân + lịch hẹn hôm nay (check-in) + tiếp nhận vãng lai. */
const SelectedPatientPanel: React.FC<{
  patient: ReceptionPatient;
  onClear: () => void;
  onQueued: (apt: AppointmentItem) => void;
}> = ({ patient, onClear, onQueued }) => {
  const today = todayIso();
  const [priorities, setPriorities] = React.useState<Record<string, QueuePriority>>({});

  const appointmentsQuery = useQuery({
    queryKey: ['appointments', 'patient-today', patient.id, today],
    queryFn: () => appointmentService.getAppointments({ patientId: patient.id, date: today, size: 20, sortBy: 'appointmentTime', direction: 'asc' }),
  });
  const appointments = appointmentsQuery.data?.data?.content ?? appointmentsQuery.data?.data?.items ?? [];

  const checkIn = useMutation({
    mutationFn: ({ id, priority }: { id: string; priority: QueuePriority }) => receptionService.checkIn(id, priority),
    onSuccess: (res) => {
      appointmentsQuery.refetch();
      onQueued(res.data);
    },
  });

  const age = ageFromDob(patient.dateOfBirth);

  return (
    <Card className="border-teal-200 bg-white">
      <CardHeader className="pb-3 border-b border-slate-100">
        <div className="flex items-start justify-between gap-3">
          <div>
            <CardTitle className="text-sm font-bold text-slate-800 flex items-center gap-2">
              <ClipboardPlus className="h-4 w-4 text-teal-600" /> 2. Tiếp nhận: {patient.fullName}
            </CardTitle>
            <CardDescription className="text-xs flex flex-wrap gap-x-3 gap-y-0.5 mt-1">
              <span className="font-mono">{patient.patientCode}</span>
              <span>{GENDER_LABELS[patient.gender] ?? patient.gender}{age !== null ? `, ${age} tuổi` : ''} ({formatDate(patient.dateOfBirth)})</span>
              <span className="flex items-center gap-1"><Phone className="h-3 w-3" />{patient.phone}</span>
              {patient.identityCardNo && <span className="flex items-center gap-1"><IdCard className="h-3 w-3" />{patient.identityCardNo}</span>}
              {patient.hasPortalAccount && <span className="text-teal-700">Có tài khoản cổng bệnh nhân</span>}
            </CardDescription>
          </div>
          <button type="button" onClick={onClear} className="rounded p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-700" aria-label="Bỏ chọn bệnh nhân">
            <X className="h-4 w-4" />
          </button>
        </div>
      </CardHeader>
      <CardContent className="p-4 space-y-5">
        {/* 2a. Lịch hẹn hôm nay */}
        <section className="space-y-2">
          <h3 className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-slate-600">
            <CalendarClock className="h-3.5 w-3.5" /> Lịch hẹn hôm nay
          </h3>
          {checkIn.isError && (
            <div className="rounded-lg border border-rose-200 bg-rose-50 p-2.5 text-xs text-rose-700">
              Check-in thất bại: {getApiErrorMessage(checkIn.error, 'Vui lòng thử lại.')}
            </div>
          )}
          {appointmentsQuery.isError ? (
            <ErrorState error={appointmentsQuery.error} onRetry={() => appointmentsQuery.refetch()} fallback="Không tải được lịch hẹn." />
          ) : appointmentsQuery.isLoading ? (
            <LoadingRows rows={2} />
          ) : appointments.length === 0 ? (
            <p className="text-xs text-slate-500">Bệnh nhân không có lịch hẹn hôm nay — dùng “Tiếp nhận khám ngay” bên dưới.</p>
          ) : (
            <ul className="space-y-2">
              {appointments.map((a) => {
                const status = APPOINTMENT_STATUS[a.status] ?? { label: a.status, className: '' };
                const canCheckIn = a.status === 'PENDING' || a.status === 'CONFIRMED';
                const priority = priorities[a.id] ?? 'NORMAL';
                const pendingThis = checkIn.isPending && checkIn.variables?.id === a.id;
                return (
                  <li key={a.id} className="flex flex-col gap-2 rounded-lg border border-slate-200 p-2.5 sm:flex-row sm:items-center sm:justify-between">
                    <div className="text-xs">
                      <div className="font-semibold text-slate-900">
                        {a.appointmentTime?.slice(0, 5)} • {a.specialtyName}
                        {a.doctorName ? ` • ${a.doctorName}` : ''}
                      </div>
                      <div className="text-slate-500">
                        {a.appointmentCode}
                        {a.reason ? ` • ${a.reason}` : ''}
                      </div>
                    </div>
                    <div className="flex items-center gap-2">
                      {a.queueNumber ? (
                        <span className="font-mono text-sm font-black text-teal-700">STT {String(a.queueNumber).padStart(3, '0')}</span>
                      ) : null}
                      <Badge variant="outline" className={`text-[11px] ${status.className}`}>{status.label}</Badge>
                      {canCheckIn && (
                        <>
                          <select
                            aria-label="Mức ưu tiên"
                            value={priority}
                            onChange={(e) => setPriorities((p) => ({ ...p, [a.id]: e.target.value as QueuePriority }))}
                            className="h-8 rounded-md border border-slate-300 bg-white px-2 text-xs"
                          >
                            {PRIORITY_OPTIONS.map((o) => (
                              <option key={o.value} value={o.value}>{o.label}</option>
                            ))}
                          </select>
                          <Button
                            size="sm"
                            className="h-8 gap-1 text-xs"
                            isLoading={pendingThis}
                            disabled={checkIn.isPending}
                            onClick={() => checkIn.mutate({ id: a.id, priority })}
                          >
                            {!pendingThis && <LogIn className="h-3.5 w-3.5" />} Check-in & cấp số
                          </Button>
                        </>
                      )}
                    </div>
                  </li>
                );
              })}
            </ul>
          )}
        </section>

        {/* 2b. Tiếp nhận vãng lai */}
        <WalkInSection patient={patient} onQueued={onQueued} />
      </CardContent>
    </Card>
  );
};

const WalkInSection: React.FC<{ patient: ReceptionPatient; onQueued: (apt: AppointmentItem) => void }> = ({ patient, onQueued }) => {
  const {
    register,
    handleSubmit,
    watch,
    setValue,
    reset,
    formState: { errors },
  } = useForm<WalkInForm>({
    resolver: zodResolver(walkInSchema),
    defaultValues: { specialtyId: '', doctorId: '', reason: '', priority: 'NORMAL' },
  });
  const specialtyId = watch('specialtyId');

  const specialtiesQuery = useQuery({ queryKey: ['specialties'], queryFn: clinicService.getSpecialties, staleTime: 300000 });
  const doctorsQuery = useQuery({
    queryKey: ['doctors', 'by-specialty', specialtyId],
    queryFn: () => clinicService.getDoctors(specialtyId),
    enabled: !!specialtyId,
    staleTime: 300000,
  });
  const specialties = (specialtiesQuery.data?.data ?? []).filter((s) => s.active);
  const doctors = doctorsQuery.data?.data ?? [];

  React.useEffect(() => {
    setValue('doctorId', '');
  }, [specialtyId, setValue]);

  const mutation = useMutation({
    mutationFn: (form: WalkInForm) =>
      receptionService.walkIn({
        patientId: patient.id,
        specialtyId: form.specialtyId,
        doctorId: form.doctorId || undefined,
        reason: form.reason || undefined,
        priority: form.priority,
      }),
    onSuccess: (res) => {
      reset({ specialtyId: '', doctorId: '', reason: '', priority: 'NORMAL' });
      onQueued(res.data);
    },
  });

  return (
    <section className="space-y-3 rounded-lg border border-slate-200 bg-slate-50/50 p-3">
      <h3 className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wide text-slate-600">
        <UserPlus className="h-3.5 w-3.5" /> Tiếp nhận khám ngay (không có lịch hẹn)
      </h3>
      {mutation.isError && (
        <div className="rounded-lg border border-rose-200 bg-rose-50 p-2.5 text-xs text-rose-700">
          {getApiErrorMessage(mutation.error, 'Không tiếp nhận được bệnh nhân. Vui lòng thử lại.')}
        </div>
      )}
      {specialtiesQuery.isError && (
        <ErrorState error={specialtiesQuery.error} onRetry={() => specialtiesQuery.refetch()} fallback="Không tải được danh sách chuyên khoa." />
      )}
      <form noValidate onSubmit={handleSubmit((v) => mutation.mutate(v))} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <FormField label="Chuyên khoa" htmlFor="walkin-specialty" required error={errors.specialtyId?.message}>
          <select id="walkin-specialty" className={inputClassName(!!errors.specialtyId)} {...register('specialtyId')}>
            <option value="">— Chọn chuyên khoa —</option>
            {specialties.map((s) => (
              <option key={s.id} value={s.id}>{s.name}</option>
            ))}
          </select>
        </FormField>
        <FormField label="Bác sĩ" htmlFor="walkin-doctor" hint="Để trống: phân theo phòng khám của chuyên khoa">
          <select id="walkin-doctor" className={inputClassName()} disabled={!specialtyId} {...register('doctorId')}>
            <option value="">— Theo phân công —</option>
            {doctors.map((d) => (
              <option key={d.id} value={d.id}>{d.fullName}{d.roomName ? ` (${d.roomName})` : ''}</option>
            ))}
          </select>
        </FormField>
        <FormField label="Lý do khám" htmlFor="walkin-reason" error={errors.reason?.message}>
          <input id="walkin-reason" className={inputClassName(!!errors.reason)} placeholder="VD: Sốt, ho 3 ngày" {...register('reason')} />
        </FormField>
        <FormField label="Mức ưu tiên" htmlFor="walkin-priority" error={errors.priority?.message}>
          <select id="walkin-priority" className={inputClassName()} {...register('priority')}>
            {PRIORITY_OPTIONS.map((o) => (
              <option key={o.value} value={o.value}>{o.label}</option>
            ))}
          </select>
        </FormField>
        <div className="sm:col-span-2 flex justify-end">
          <Button type="submit" isLoading={mutation.isPending} className="gap-1.5">
            {!mutation.isPending && <ClipboardPlus className="h-4 w-4" />} Tiếp nhận & cấp số thứ tự
          </Button>
        </div>
      </form>
    </section>
  );
};

import React, { useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  CalendarOff,
  CalendarPlus,
  CheckCircle2,
  Clock,
  FileText,
  RefreshCw,
  XCircle,
} from 'lucide-react';
import { leaveService } from '@/services/leaveService';
import { getApiErrorMessage } from '@/services/authService';
import {
  CreateLeaveFormValues,
  LEAVE_STATUS_LABELS,
  LEAVE_TYPE_LABELS,
  LEAVE_TYPE_OPTIONS,
  LeaveRequestItem,
  countInclusiveDays,
  createLeaveRequestSchema,
} from '@/types/leave';
import { Card, CardContent } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { Alert } from '@/components/ui/Alert';
import { Modal } from '@/components/ui/Modal';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { EmptyState, ErrorState, LoadingRows, PageTitle, Pagination } from '@/components/feedback/PageStates';
import { formatDate, formatDateTime, todayIso } from '@/lib/utils';

function statusBadge(status: string) {
  switch (status) {
    case 'APPROVED':
      return <Badge variant="success">{LEAVE_STATUS_LABELS[status]}</Badge>;
    case 'REJECTED':
      return <Badge variant="destructive">{LEAVE_STATUS_LABELS[status]}</Badge>;
    case 'CANCELLED':
      return <Badge variant="secondary">{LEAVE_STATUS_LABELS[status]}</Badge>;
    default:
      return <Badge variant="warning">{LEAVE_STATUS_LABELS[status] ?? status}</Badge>;
  }
}

export const StaffLeaveRequestsPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [page, setPage] = useState<number>(0);
  const [showCreateModal, setShowCreateModal] = useState<boolean>(false);
  const [cancellingItem, setCancellingItem] = useState<LeaveRequestItem | null>(null);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'destructive'; text: string } | null>(null);

  const summaryQuery = useQuery({
    queryKey: ['leave-requests', 'my', 'summary'],
    queryFn: leaveService.getMySummary,
  });

  const listQuery = useQuery({
    queryKey: ['leave-requests', 'my', { statusFilter, page }],
    queryFn: () =>
      leaveService.getMyRequests({
        status: statusFilter === 'ALL' ? undefined : statusFilter,
        page,
        size: 10,
      }),
  });

  const cancelMutation = useMutation({
    mutationFn: (id: string) => leaveService.cancelMyRequest(id),
    onSuccess: (res) => {
      setCancellingItem(null);
      setFeedback({
        type: 'success',
        text: `Đã hủy đơn xin nghỉ phép ${res.data.requestCode}.`,
      });
      queryClient.invalidateQueries({ queryKey: ['leave-requests'] });
    },
    onError: (err) => {
      setFeedback({
        type: 'destructive',
        text: getApiErrorMessage(err, 'Không thể hủy đơn xin nghỉ phép.'),
      });
    },
  });

  const summary = summaryQuery.data?.data;
  const pageData = listQuery.data?.data;
  const items = pageData?.items ?? [];

  return (
    <div className="space-y-6 animate-in fade-in duration-200">
      <PageTitle
        icon={CalendarOff}
        title="Đơn Xin Nghỉ Phép"
        description="Điền đơn xin nghỉ phép, ghi chú bàn giao công việc và theo dõi kết quả phê duyệt từ Quản trị viên."
        actions={
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              className="gap-1.5"
              onClick={() => {
                summaryQuery.refetch();
                listQuery.refetch();
              }}
              isLoading={listQuery.isFetching}
            >
              <RefreshCw className="h-4 w-4" /> Làm mới
            </Button>
            <Button size="sm" className="gap-1.5" onClick={() => setShowCreateModal(true)}>
              <CalendarPlus className="h-4 w-4" /> Tạo đơn xin nghỉ phép
            </Button>
          </div>
        }
      />

      {feedback && (
        <Alert
          variant={feedback.type}
          onClick={() => setFeedback(null)}
          className="cursor-pointer"
        >
          {feedback.text}
        </Alert>
      )}

      {/* 4 Summary KPI Cards */}
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <Card className="border-amber-200 bg-amber-50/40">
          <CardContent className="flex items-center justify-between p-4">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-amber-800">Chờ duyệt</p>
              <p className="mt-1 text-2xl font-black text-amber-900">{summary?.pendingCount ?? 0}</p>
            </div>
            <Clock className="h-7 w-7 text-amber-500" />
          </CardContent>
        </Card>
        <Card className="border-emerald-200 bg-emerald-50/40">
          <CardContent className="flex items-center justify-between p-4">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-emerald-800">Đã duyệt</p>
              <p className="mt-1 text-2xl font-black text-emerald-900">{summary?.approvedCount ?? 0}</p>
            </div>
            <CheckCircle2 className="h-7 w-7 text-emerald-500" />
          </CardContent>
        </Card>
        <Card className="border-rose-200 bg-rose-50/40">
          <CardContent className="flex items-center justify-between p-4">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-rose-800">Đã từ chối</p>
              <p className="mt-1 text-2xl font-black text-rose-900">{summary?.rejectedCount ?? 0}</p>
            </div>
            <XCircle className="h-7 w-7 text-rose-500" />
          </CardContent>
        </Card>
        <Card className="border-teal-200 bg-teal-50/40">
          <CardContent className="flex items-center justify-between p-4">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-teal-800">Ngày đã nghỉ (năm nay)</p>
              <p className="mt-1 text-2xl font-black text-teal-900">{summary?.approvedDaysThisYear ?? 0} ngày</p>
            </div>
            <FileText className="h-7 w-7 text-teal-600" />
          </CardContent>
        </Card>
      </div>

      {/* Filter & List */}
      <Card>
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 p-4">
          <div className="flex flex-wrap items-center gap-2">
            {[
              { value: 'ALL', label: 'Tất cả' },
              { value: 'PENDING', label: 'Chờ duyệt' },
              { value: 'APPROVED', label: 'Đã duyệt' },
              { value: 'REJECTED', label: 'Đã từ chối' },
              { value: 'CANCELLED', label: 'Đã hủy' },
            ].map((tab) => (
              <button
                key={tab.value}
                type="button"
                onClick={() => {
                  setStatusFilter(tab.value);
                  setPage(0);
                }}
                className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ${
                  statusFilter === tab.value
                    ? 'bg-teal-600 text-white shadow-sm'
                    : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>
          <span className="text-xs text-slate-500">
            Tổng: <strong>{pageData?.totalElements ?? 0}</strong> đơn
          </span>
        </div>

        {listQuery.isLoading ? (
          <LoadingRows />
        ) : listQuery.isError ? (
          <ErrorState error={listQuery.error} onRetry={() => listQuery.refetch()} />
        ) : items.length === 0 ? (
          <EmptyState
            title="Chưa có đơn xin nghỉ phép nào"
            description="Bấm 'Tạo đơn xin nghỉ phép' để gửi yêu cầu nghỉ phép đến Quản trị viên."
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Mã đơn</th>
                  <th className="px-4 py-3">Loại phép</th>
                  <th className="px-4 py-3">Thời gian nghỉ</th>
                  <th className="px-4 py-3">Lý do & Bàn giao</th>
                  <th className="px-4 py-3">Trạng thái</th>
                  <th className="px-4 py-3">Phản hồi từ Admin</th>
                  <th className="px-4 py-3 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {items.map((item) => (
                  <tr key={item.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-3 align-top">
                      <div className="font-mono text-xs font-bold text-teal-700">{item.requestCode}</div>
                      <div className="mt-0.5 text-[11px] text-slate-400">{formatDateTime(item.createdAt)}</div>
                    </td>
                    <td className="px-4 py-3 align-top text-xs font-semibold text-slate-800">
                      {LEAVE_TYPE_LABELS[item.leaveType] ?? item.leaveType}
                    </td>
                    <td className="px-4 py-3 align-top">
                      <div className="text-xs font-semibold text-slate-800">
                        {formatDate(item.startDate)} → {formatDate(item.endDate)}
                      </div>
                      <div className="mt-0.5 text-[11px] font-medium text-teal-700">
                        {item.totalDays} ngày
                      </div>
                    </td>
                    <td className="max-w-xs px-4 py-3 align-top">
                      <p className="text-xs text-slate-700 whitespace-pre-line">{item.reason}</p>
                      {item.handoverNotes && (
                        <p className="mt-1 text-[11px] text-slate-500">
                          <span className="font-semibold">Bàn giao:</span> {item.handoverNotes}
                        </p>
                      )}
                    </td>
                    <td className="px-4 py-3 align-top">{statusBadge(item.status)}</td>
                    <td className="max-w-xs px-4 py-3 align-top text-xs">
                      {item.reviewedAt ? (
                        <div>
                          <div className="font-medium text-slate-700">
                            {item.reviewNote || (item.status === 'APPROVED' ? 'Đã phê duyệt' : '—')}
                          </div>
                          <div className="mt-0.5 text-[11px] text-slate-400">
                            Bởi @{item.reviewedByName ?? 'admin'} · {formatDateTime(item.reviewedAt)}
                          </div>
                        </div>
                      ) : (
                        <span className="text-slate-400">Chưa xử lý</span>
                      )}
                    </td>
                    <td className="px-4 py-3 align-top text-right">
                      {item.status === 'PENDING' && (
                        <Button
                          size="sm"
                          variant="outline"
                          className="h-8 text-xs text-rose-600 hover:border-rose-300 hover:bg-rose-50"
                          onClick={() => setCancellingItem(item)}
                        >
                          Hủy đơn
                        </Button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {pageData && pageData.totalPages > 1 && (
          <Pagination
            page={pageData.page}
            totalPages={pageData.totalPages}
            totalElements={pageData.totalElements}
            onChange={setPage}
          />
        )}
      </Card>

      {showCreateModal && (
        <CreateLeaveModal
          onClose={() => setShowCreateModal(false)}
          onCreated={(created) => {
            setShowCreateModal(false);
            setFeedback({
              type: 'success',
              text: `Đã gửi đơn xin nghỉ phép ${created.requestCode} (${created.totalDays} ngày) đến Quản trị viên.`,
            });
            queryClient.invalidateQueries({ queryKey: ['leave-requests'] });
          }}
        />
      )}

      {cancellingItem && (
        <Modal
          open
          onClose={() => setCancellingItem(null)}
          title="Xác nhận hủy đơn xin nghỉ phép"
          description={`Mã đơn ${cancellingItem.requestCode} · ${formatDate(cancellingItem.startDate)} → ${formatDate(cancellingItem.endDate)}`}
          footer={
            <>
              <Button variant="outline" onClick={() => setCancellingItem(null)}>
                Đóng
              </Button>
              <Button
                variant="destructive"
                isLoading={cancelMutation.isPending}
                onClick={() => cancelMutation.mutate(cancellingItem.id)}
              >
                Xác nhận hủy đơn
              </Button>
            </>
          }
        >
          <p className="text-sm text-slate-600">
            Đơn xin nghỉ phép sẽ được chuyển sang trạng thái <strong>Đã hủy</strong> (vẫn lưu vết lịch sử). Bạn có chắc chắn muốn hủy?
          </p>
        </Modal>
      )}
    </div>
  );
};

function CreateLeaveModal({
  onClose,
  onCreated,
}: {
  onClose: () => void;
  onCreated: (created: LeaveRequestItem) => void;
}) {
  const today = todayIso();

  const {
    register,
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<CreateLeaveFormValues>({
    resolver: zodResolver(createLeaveRequestSchema),
    defaultValues: {
      leaveType: 'ANNUAL_LEAVE',
      startDate: today,
      endDate: today,
      reason: '',
      handoverNotes: '',
    },
  });

  const startDate = useWatch({ control, name: 'startDate' });
  const endDate = useWatch({ control, name: 'endDate' });
  const totalDays = countInclusiveDays(startDate, endDate);

  const createMutation = useMutation({
    mutationFn: (values: CreateLeaveFormValues) => leaveService.createRequest(values),
    onSuccess: (res) => onCreated(res.data),
  });

  const submit = handleSubmit((values) => createMutation.mutate(values));

  return (
    <Modal
      open
      size="lg"
      onClose={onClose}
      title="Điền đơn xin nghỉ phép"
      description="Đơn sẽ được gửi trực tiếp tới Quản trị viên (Admin) xem xét phê duyệt hoặc từ chối."
      footer={
        <>
          <Button variant="outline" onClick={onClose}>
            Đóng
          </Button>
          <Button isLoading={createMutation.isPending} onClick={submit}>
            Gửi đơn xin nghỉ phép
          </Button>
        </>
      }
    >
      <form className="space-y-4" onSubmit={submit}>
        {createMutation.isError && (
          <Alert variant="destructive">
            {getApiErrorMessage(createMutation.error, 'Không thể gửi đơn xin nghỉ phép.')}
          </Alert>
        )}

        <FormField label="Loại nghỉ phép" htmlFor="leaveType" required error={errors.leaveType?.message}>
          <select id="leaveType" {...register('leaveType')} className={inputClassName(!!errors.leaveType)}>
            {LEAVE_TYPE_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
        </FormField>

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <FormField label="Nghỉ từ ngày" htmlFor="startDate" required error={errors.startDate?.message}>
            <input
              id="startDate"
              type="date"
              min={today}
              {...register('startDate')}
              className={inputClassName(!!errors.startDate)}
            />
          </FormField>

          <FormField label="Đến hết ngày" htmlFor="endDate" required error={errors.endDate?.message}>
            <input
              id="endDate"
              type="date"
              min={startDate || today}
              {...register('endDate')}
              className={inputClassName(!!errors.endDate)}
            />
          </FormField>
        </div>

        <div className="rounded-lg border border-teal-200 bg-teal-50/70 px-3.5 py-2.5 text-xs text-teal-900">
          Tổng thời gian nghỉ dự kiến:{' '}
          <strong className="font-bold">
            {totalDays > 0 ? `${totalDays} ngày` : 'Chưa hợp lệ'}
          </strong>
          {startDate && endDate && totalDays > 0 && (
            <span className="ml-2 text-teal-700">
              ({formatDate(startDate)} → {formatDate(endDate)})
            </span>
          )}
        </div>

        <FormField label="Lý do xin nghỉ phép" htmlFor="reason" required error={errors.reason?.message}>
          <textarea
            id="reason"
            rows={3}
            {...register('reason')}
            placeholder="VD: Nghỉ phép năm giải quyết việc gia đình / Khám sức khỏe định kỳ..."
            className={`${inputClassName(!!errors.reason)} h-auto py-2`}
          />
        </FormField>

        <FormField
          label="Ghi chú bàn giao công việc / Người trực thay"
          htmlFor="handoverNotes"
          hint="Không bắt buộc — giúp Admin sắp xếp lịch trực và phòng khám thuận lợi hơn"
          error={errors.handoverNotes?.message}
        >
          <textarea
            id="handoverNotes"
            rows={2}
            {...register('handoverNotes')}
            placeholder="VD: Đã trao đổi với BS. Hoàng Minh Đức hỗ trợ ca khám buổi sáng tại Phòng Nội 101..."
            className={`${inputClassName(!!errors.handoverNotes)} h-auto py-2`}
          />
        </FormField>
      </form>
    </Modal>
  );
}

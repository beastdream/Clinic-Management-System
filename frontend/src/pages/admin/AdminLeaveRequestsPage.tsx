import React, { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  CalendarCheck2,
  CheckCircle2,
  Clock,
  RefreshCw,
  Search,
  ThumbsDown,
  ThumbsUp,
  XCircle,
} from 'lucide-react';
import { leaveService } from '@/services/leaveService';
import { getApiErrorMessage } from '@/services/authService';
import {
  LEAVE_STATUS_LABELS,
  LEAVE_TYPE_LABELS,
  LeaveRequestItem,
  RejectLeaveFormValues,
  STAFF_ROLE_LABELS,
  rejectLeaveSchema,
} from '@/types/leave';
import { Card, CardContent } from '@/components/ui/Card';
import { Button } from '@/components/ui/Button';
import { Badge } from '@/components/ui/Badge';
import { Alert } from '@/components/ui/Alert';
import { Modal } from '@/components/ui/Modal';
import { FormField, inputClassName } from '@/components/ui/FormField';
import { EmptyState, ErrorState, LoadingRows, PageTitle, Pagination } from '@/components/feedback/PageStates';
import { formatDate, formatDateTime } from '@/lib/utils';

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

export const AdminLeaveRequestsPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [search, setSearch] = useState<string>('');
  const [debouncedSearch, setDebouncedSearch] = useState<string>('');
  const [page, setPage] = useState<number>(0);

  const [approvingItem, setApprovingItem] = useState<LeaveRequestItem | null>(null);
  const [approveNote, setApproveNote] = useState<string>('');
  const [rejectingItem, setRejectingItem] = useState<LeaveRequestItem | null>(null);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'destructive'; text: string } | null>(null);

  useEffect(() => {
    const t = setTimeout(() => {
      setDebouncedSearch(search.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(t);
  }, [search]);

  const summaryQuery = useQuery({
    queryKey: ['admin', 'leave-requests', 'summary'],
    queryFn: leaveService.getAdminSummary,
  });

  const listQuery = useQuery({
    queryKey: ['admin', 'leave-requests', { statusFilter, debouncedSearch, page }],
    queryFn: () =>
      leaveService.getAdminRequests({
        status: statusFilter === 'ALL' ? undefined : statusFilter,
        search: debouncedSearch || undefined,
        page,
        size: 10,
      }),
  });

  const approveMutation = useMutation({
    mutationFn: ({ id, note }: { id: string; note?: string }) => leaveService.approveRequest(id, note),
    onSuccess: (res) => {
      setApprovingItem(null);
      setApproveNote('');
      setFeedback({
        type: 'success',
        text: `Đã phê duyệt đơn nghỉ phép ${res.data.requestCode} của ${res.data.staffName}.`,
      });
      queryClient.invalidateQueries({ queryKey: ['admin', 'leave-requests'] });
      queryClient.invalidateQueries({ queryKey: ['admin', 'staff'] });
    },
    onError: (err) => {
      setFeedback({
        type: 'destructive',
        text: getApiErrorMessage(err, 'Không thể phê duyệt đơn nghỉ phép.'),
      });
    },
  });

  const summary = summaryQuery.data?.data;
  const pageData = listQuery.data?.data;
  const items = pageData?.items ?? [];

  return (
    <div className="space-y-6 animate-in fade-in duration-200">
      <PageTitle
        icon={CalendarCheck2}
        title="Phê Duyệt Đơn Xin Nghỉ Phép"
        description="Xem xét, đồng ý hoặc từ chối đơn xin nghỉ phép của Bác sĩ, Tiếp tân, Thu ngân và Dược sĩ. Đơn được duyệt trùng hôm nay sẽ tự động chuyển trạng thái nhân sự sang Nghỉ phép."
        actions={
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
        }
      />

      {feedback && (
        <Alert variant={feedback.type} onClick={() => setFeedback(null)} className="cursor-pointer">
          {feedback.text}
        </Alert>
      )}

      {/* Summary KPI cards */}
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <Card className="border-amber-200 bg-amber-50/40">
          <CardContent className="flex items-center justify-between p-4">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-amber-800">Đơn chờ duyệt</p>
              <p className="mt-1 text-2xl font-black text-amber-900">{summary?.pendingCount ?? 0}</p>
            </div>
            <Clock className="h-7 w-7 text-amber-500" />
          </CardContent>
        </Card>
        <Card className="border-emerald-200 bg-emerald-50/40">
          <CardContent className="flex items-center justify-between p-4">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-emerald-800">Đã phê duyệt</p>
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
        <Card className="border-slate-200 bg-white">
          <CardContent className="flex items-center justify-between p-4">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-slate-600">Tổng số đơn</p>
              <p className="mt-1 text-2xl font-black text-slate-900">{summary?.totalRequests ?? 0}</p>
            </div>
            <CalendarCheck2 className="h-7 w-7 text-teal-600" />
          </CardContent>
        </Card>
      </div>

      {/* Filters & Table */}
      <Card>
        <div className="flex flex-col gap-3 border-b border-slate-100 p-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Tìm theo mã đơn, tên / mã nhân viên hoặc lý do..."
              className={`${inputClassName()} pl-9`}
            />
          </div>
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
        </div>

        {listQuery.isLoading ? (
          <LoadingRows />
        ) : listQuery.isError ? (
          <ErrorState error={listQuery.error} onRetry={() => listQuery.refetch()} />
        ) : items.length === 0 ? (
          <EmptyState
            title="Không có đơn xin nghỉ phép nào"
            description="Khi nhân sự gửi đơn xin nghỉ phép, danh sách đơn chờ duyệt sẽ xuất hiện tại đây."
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Mã đơn</th>
                  <th className="px-4 py-3">Nhân sự & Vai trò</th>
                  <th className="px-4 py-3">Loại & Thời gian nghỉ</th>
                  <th className="px-4 py-3">Lý do & Bàn giao</th>
                  <th className="px-4 py-3">Trạng thái</th>
                  <th className="px-4 py-3 text-right">Xử lý</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {items.map((item) => (
                  <tr key={item.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-3 align-top">
                      <div className="font-mono text-xs font-bold text-teal-700">{item.requestCode}</div>
                      <div className="mt-0.5 text-[11px] text-slate-400">{formatDateTime(item.createdAt)}</div>
                    </td>
                    <td className="px-4 py-3 align-top">
                      <div className="text-xs font-bold text-slate-900">{item.staffName}</div>
                      <div className="mt-0.5 text-[11px] text-slate-500">
                        {item.staffCode}
                        {item.specialtyName ? ` · ${item.specialtyName}` : ''}
                        {item.roomName ? ` · ${item.roomName}` : ''}
                      </div>
                      <div className="mt-1 flex flex-wrap gap-1">
                        {item.staffRoles.map((r) => (
                          <Badge key={r} variant="info" className="text-[10px]">
                            {STAFF_ROLE_LABELS[r] ?? r}
                          </Badge>
                        ))}
                      </div>
                    </td>
                    <td className="px-4 py-3 align-top">
                      <div className="text-xs font-semibold text-slate-800">
                        {LEAVE_TYPE_LABELS[item.leaveType] ?? item.leaveType}
                      </div>
                      <div className="mt-0.5 text-xs text-slate-700">
                        {formatDate(item.startDate)} → {formatDate(item.endDate)}
                      </div>
                      <div className="mt-0.5 text-[11px] font-semibold text-teal-700">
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
                      {item.reviewNote && (
                        <p className="mt-1.5 rounded bg-slate-100 px-2 py-1 text-[11px] text-slate-600">
                          <span className="font-semibold">Admin:</span> {item.reviewNote}
                        </p>
                      )}
                    </td>
                    <td className="px-4 py-3 align-top">
                      {statusBadge(item.status)}
                      {item.reviewedAt && (
                        <div className="mt-1 text-[10px] text-slate-400">
                          {formatDateTime(item.reviewedAt)}
                        </div>
                      )}
                    </td>
                    <td className="px-4 py-3 align-top text-right">
                      {item.status === 'PENDING' ? (
                        <div className="flex justify-end gap-1.5">
                          <Button
                            size="sm"
                            className="h-8 gap-1 bg-emerald-600 text-xs hover:bg-emerald-700"
                            onClick={() => {
                              setApprovingItem(item);
                              setApproveNote('');
                            }}
                          >
                            <ThumbsUp className="h-3.5 w-3.5" /> Đồng ý
                          </Button>
                          <Button
                            size="sm"
                            variant="destructive"
                            className="h-8 gap-1 text-xs"
                            onClick={() => setRejectingItem(item)}
                          >
                            <ThumbsDown className="h-3.5 w-3.5" /> Từ chối
                          </Button>
                        </div>
                      ) : (
                        <span className="text-xs text-slate-400">Đã xử lý</span>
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

      {/* Approve Modal */}
      {approvingItem && (
        <Modal
          open
          onClose={() => setApprovingItem(null)}
          title="Phê duyệt đơn xin nghỉ phép"
          description={`${approvingItem.requestCode} · ${approvingItem.staffName} (${formatDate(approvingItem.startDate)} → ${formatDate(approvingItem.endDate)}, ${approvingItem.totalDays} ngày)`}
          footer={
            <>
              <Button variant="outline" onClick={() => setApprovingItem(null)}>
                Hủy
              </Button>
              <Button
                className="bg-emerald-600 hover:bg-emerald-700"
                isLoading={approveMutation.isPending}
                onClick={() => approveMutation.mutate({ id: approvingItem.id, note: approveNote })}
              >
                Xác nhận đồng ý
              </Button>
            </>
          }
        >
          <div className="space-y-3">
            <div className="rounded-lg bg-slate-50 p-3 text-xs text-slate-700">
              <p>
                <strong>Lý do:</strong> {approvingItem.reason}
              </p>
              {approvingItem.handoverNotes && (
                <p className="mt-1">
                  <strong>Bàn giao:</strong> {approvingItem.handoverNotes}
                </p>
              )}
            </div>
            <FormField label="Ghi chú phê duyệt (tùy chọn)" htmlFor="approveNote">
              <textarea
                id="approveNote"
                rows={2}
                value={approveNote}
                onChange={(e) => setApproveNote(e.target.value)}
                placeholder="VD: Đồng ý cho nghỉ, đã bố trí nhân sự trực thay..."
                className={`${inputClassName()} h-auto py-2`}
              />
            </FormField>
          </div>
        </Modal>
      )}

      {/* Reject Modal */}
      {rejectingItem && (
        <RejectLeaveModal
          item={rejectingItem}
          onClose={() => setRejectingItem(null)}
          onRejected={(rejected) => {
            setRejectingItem(null);
            setFeedback({
              type: 'success',
              text: `Đã từ chối đơn nghỉ phép ${rejected.requestCode} của ${rejected.staffName}.`,
            });
            queryClient.invalidateQueries({ queryKey: ['admin', 'leave-requests'] });
          }}
        />
      )}
    </div>
  );
};

function RejectLeaveModal({
  item,
  onClose,
  onRejected,
}: {
  item: LeaveRequestItem;
  onClose: () => void;
  onRejected: (rejected: LeaveRequestItem) => void;
}) {
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<RejectLeaveFormValues>({
    resolver: zodResolver(rejectLeaveSchema),
    defaultValues: { reviewNote: '' },
  });

  const rejectMutation = useMutation({
    mutationFn: (values: RejectLeaveFormValues) =>
      leaveService.rejectRequest(item.id, values.reviewNote),
    onSuccess: (res) => onRejected(res.data),
  });

  const submit = handleSubmit((values) => rejectMutation.mutate(values));

  return (
    <Modal
      open
      onClose={onClose}
      title="Từ chối đơn xin nghỉ phép"
      description={`${item.requestCode} · ${item.staffName} (${formatDate(item.startDate)} → ${formatDate(item.endDate)})`}
      footer={
        <>
          <Button variant="outline" onClick={onClose}>
            Đóng
          </Button>
          <Button variant="destructive" isLoading={rejectMutation.isPending} onClick={submit}>
            Xác nhận từ chối
          </Button>
        </>
      }
    >
      <form className="space-y-3" onSubmit={submit}>
        {rejectMutation.isError && (
          <Alert variant="destructive">
            {getApiErrorMessage(rejectMutation.error, 'Không thể từ chối đơn xin nghỉ phép.')}
          </Alert>
        )}
        <FormField
          label="Lý do từ chối"
          htmlFor="reviewNote"
          required
          error={errors.reviewNote?.message}
        >
          <textarea
            id="reviewNote"
            rows={3}
            {...register('reviewNote')}
            placeholder="VD: Ngày này phòng khám thiếu bác sĩ trực chuyên khoa, đề nghị điều chỉnh lịch nghỉ sang tuần sau..."
            className={`${inputClassName(!!errors.reviewNote)} h-auto py-2`}
          />
        </FormField>
      </form>
    </Modal>
  );
}

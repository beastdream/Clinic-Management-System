import { z } from 'zod';

export type LeaveType =
  | 'ANNUAL_LEAVE'
  | 'SICK_LEAVE'
  | 'PERSONAL_LEAVE'
  | 'MATERNITY_LEAVE'
  | 'UNPAID_LEAVE';

export type LeaveStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';

export const LEAVE_TYPE_OPTIONS: { value: LeaveType; label: string }[] = [
  { value: 'ANNUAL_LEAVE', label: 'Nghỉ phép năm' },
  { value: 'SICK_LEAVE', label: 'Nghỉ ốm / Khám chữa bệnh' },
  { value: 'PERSONAL_LEAVE', label: 'Nghỉ việc riêng' },
  { value: 'MATERNITY_LEAVE', label: 'Nghỉ thai sản' },
  { value: 'UNPAID_LEAVE', label: 'Nghỉ không lương' },
];

export const LEAVE_TYPE_LABELS: Record<string, string> = {
  ANNUAL_LEAVE: 'Nghỉ phép năm',
  SICK_LEAVE: 'Nghỉ ốm',
  PERSONAL_LEAVE: 'Nghỉ việc riêng',
  MATERNITY_LEAVE: 'Nghỉ thai sản',
  UNPAID_LEAVE: 'Nghỉ không lương',
};

export const LEAVE_STATUS_LABELS: Record<string, string> = {
  PENDING: 'Chờ duyệt',
  APPROVED: 'Đã duyệt',
  REJECTED: 'Đã từ chối',
  CANCELLED: 'Đã hủy',
};

export const STAFF_ROLE_LABELS: Record<string, string> = {
  ROLE_DOCTOR: 'Bác sĩ',
  ROLE_RECEPTIONIST: 'Tiếp tân',
  ROLE_CASHIER: 'Thu ngân',
  ROLE_PHARMACIST: 'Dược sĩ',
  ROLE_ADMIN: 'Quản trị viên',
};

export interface LeaveRequestItem {
  id: string;
  requestCode: string;
  staffId: string;
  staffCode?: string | null;
  staffName: string;
  staffPhone?: string | null;
  staffStatus?: string | null;
  staffRoles: string[];
  specialtyName?: string | null;
  roomName?: string | null;
  leaveType: LeaveType;
  startDate: string;
  endDate: string;
  totalDays: number;
  reason: string;
  handoverNotes?: string | null;
  status: LeaveStatus;
  reviewedBy?: string | null;
  reviewedByName?: string | null;
  reviewedAt?: string | null;
  reviewNote?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface LeaveSummary {
  totalRequests: number;
  pendingCount: number;
  approvedCount: number;
  rejectedCount: number;
  cancelledCount: number;
  approvedDaysThisYear: number;
}

export const createLeaveRequestSchema = z
  .object({
    leaveType: z.enum([
      'ANNUAL_LEAVE',
      'SICK_LEAVE',
      'PERSONAL_LEAVE',
      'MATERNITY_LEAVE',
      'UNPAID_LEAVE',
    ]),
    startDate: z.string().min(1, 'Vui lòng chọn ngày bắt đầu nghỉ'),
    endDate: z.string().min(1, 'Vui lòng chọn ngày kết thúc nghỉ'),
    reason: z
      .string()
      .trim()
      .min(5, 'Lý do xin nghỉ tối thiểu 5 ký tự')
      .max(1000, 'Lý do xin nghỉ tối đa 1000 ký tự'),
    handoverNotes: z
      .string()
      .trim()
      .max(1000, 'Ghi chú bàn giao tối đa 1000 ký tự')
      .optional()
      .or(z.literal('')),
  })
  .refine((data) => !data.startDate || !data.endDate || data.endDate >= data.startDate, {
    path: ['endDate'],
    message: 'Ngày kết thúc phải bằng hoặc sau ngày bắt đầu nghỉ',
  });

export type CreateLeaveFormValues = z.infer<typeof createLeaveRequestSchema>;

export const rejectLeaveSchema = z.object({
  reviewNote: z
    .string()
    .trim()
    .min(3, 'Vui lòng nhập lý do từ chối (tối thiểu 3 ký tự)')
    .max(500, 'Lý do tối đa 500 ký tự'),
});

export type RejectLeaveFormValues = z.infer<typeof rejectLeaveSchema>;

export function countInclusiveDays(startDate?: string, endDate?: string): number {
  if (!startDate || !endDate || endDate < startDate) return 0;
  const start = new Date(`${startDate}T00:00:00`);
  const end = new Date(`${endDate}T00:00:00`);
  const diff = Math.round((end.getTime() - start.getTime()) / (24 * 3600 * 1000)) + 1;
  return diff > 0 ? diff : 0;
}

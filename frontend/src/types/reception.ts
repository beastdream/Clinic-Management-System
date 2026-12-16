import { z } from 'zod';

/** Mức ưu tiên khi cấp số thứ tự. */
export type QueuePriority = 'NORMAL' | 'ELDERLY' | 'PREGNANT' | 'EMERGENCY';

export const PRIORITY_OPTIONS: { value: QueuePriority; label: string }[] = [
  { value: 'NORMAL', label: 'Thường' },
  { value: 'ELDERLY', label: 'Người cao tuổi' },
  { value: 'PREGNANT', label: 'Phụ nữ mang thai' },
  { value: 'EMERGENCY', label: 'Cấp cứu' },
];

export const PRIORITY_LABELS: Record<string, string> = Object.fromEntries(
  PRIORITY_OPTIONS.map((o) => [o.value, o.label])
);

/** Thông tin hành chính bệnh nhân tại quầy tiếp đón (không có dữ liệu lâm sàng). */
export interface ReceptionPatient {
  id: string;
  patientCode: string;
  fullName: string;
  dateOfBirth: string;
  gender: 'MALE' | 'FEMALE' | 'OTHER';
  phone: string;
  identityCardNo?: string;
  email?: string;
  address?: string;
  hasPortalAccount: boolean;
}

export type QueueStatus = 'WAITING' | 'CALLING' | 'IN_CONSULTATION' | 'COMPLETED' | 'SKIPPED';

export interface QueueItem {
  queueId: string;
  queueNumber: number;
  queueDate: string;
  priority: QueuePriority;
  status: QueueStatus;
  patientId: string;
  patientCode?: string;
  patientName?: string;
  patientPhone?: string;
  patientDateOfBirth?: string;
  appointmentId?: string;
  appointmentCode?: string;
  appointmentType?: string;
  specialtyName?: string;
  doctorName?: string;
  roomId: string;
  roomName?: string;
  checkedInAt?: string;
}

export const QUEUE_STATUS_LABELS: Record<QueueStatus, { label: string; className: string }> = {
  WAITING: { label: 'Đang chờ khám', className: 'bg-amber-50 text-amber-700 border-amber-200' },
  CALLING: { label: 'Đang gọi', className: 'bg-sky-50 text-sky-700 border-sky-200' },
  IN_CONSULTATION: { label: 'Đang khám', className: 'bg-indigo-50 text-indigo-700 border-indigo-200' },
  COMPLETED: { label: 'Đã khám xong', className: 'bg-emerald-50 text-emerald-700 border-emerald-200' },
  SKIPPED: { label: 'Đã hủy / vắng', className: 'bg-slate-100 text-slate-500 border-slate-200' },
};

const PHONE_REGEX = /^(0|\+84)\d{9}$/;
const ID_CARD_REGEX = /^(\d{9}|\d{12})$/;

/** Đăng ký hồ sơ bệnh nhân mới tại quầy. Khớp với validation phía Backend (RegisterPatientRequest). */
export const registerPatientSchema = z.object({
  fullName: z
    .string()
    .trim()
    .min(2, 'Họ và tên tối thiểu 2 ký tự')
    .max(100, 'Họ và tên tối đa 100 ký tự'),
  dateOfBirth: z
    .string()
    .min(1, 'Vui lòng chọn ngày sinh')
    .refine((v) => !Number.isNaN(Date.parse(v)) && new Date(v) < new Date(), 'Ngày sinh phải trước ngày hôm nay')
    .refine((v) => new Date(v).getFullYear() >= 1900, 'Năm sinh không hợp lệ'),
  gender: z.enum(['MALE', 'FEMALE', 'OTHER'], { errorMap: () => ({ message: 'Vui lòng chọn giới tính' }) }),
  phone: z.string().trim().regex(PHONE_REGEX, 'Số điện thoại không hợp lệ (VD: 0912345678)'),
  identityCardNo: z
    .string()
    .trim()
    .refine((v) => v === '' || ID_CARD_REGEX.test(v), 'Số CCCD/CMND phải gồm 12 (hoặc 9) chữ số'),
  email: z
    .string()
    .trim()
    .refine((v) => v === '' || z.string().email().safeParse(v).success, 'Email không hợp lệ'),
  address: z.string().trim().max(255, 'Địa chỉ tối đa 255 ký tự'),
  emergencyContactName: z.string().trim().max(100, 'Tối đa 100 ký tự'),
  emergencyContactPhone: z
    .string()
    .trim()
    .refine((v) => v === '' || PHONE_REGEX.test(v), 'Số điện thoại người liên hệ không hợp lệ'),
  allergies: z.string().trim().max(500, 'Tối đa 500 ký tự'),
});

export type RegisterPatientForm = z.infer<typeof registerPatientSchema>;

/** Tiếp nhận vãng lai: chọn chuyên khoa (bắt buộc), bác sĩ (tùy chọn), lý do, mức ưu tiên. */
export const walkInSchema = z.object({
  specialtyId: z.string().min(1, 'Vui lòng chọn chuyên khoa khám'),
  doctorId: z.string(),
  reason: z.string().trim().max(500, 'Lý do khám tối đa 500 ký tự'),
  priority: z.enum(['NORMAL', 'ELDERLY', 'PREGNANT', 'EMERGENCY']),
});

export type WalkInForm = z.infer<typeof walkInSchema>;

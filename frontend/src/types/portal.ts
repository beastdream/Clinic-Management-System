import { z } from 'zod';
import type { AppointmentItem } from '@/services/appointmentService';

export interface PortalProfile {
  id: string;
  patientCode: string;
  fullName: string;
  dateOfBirth: string;
  gender: string;
  phone: string;
  identityCardNo?: string;
  email?: string;
  address?: string;
  emergencyContactName?: string;
  emergencyContactPhone?: string;
  bloodType?: string;
  allergies?: string;
  medicalHistorySummary?: string;
  status: string;
  createdAt: string;
}

export interface PortalSummary {
  profile: PortalProfile;
  upcomingAppointments: number;
  nextAppointment?: AppointmentItem | null;
  completedEncounters: number;
  activePrescriptions: number;
  unpaidInvoices: number;
  unpaidAmount: number;
}

export const APPOINTMENT_STATUS_LABELS: Record<string, string> = {
  PENDING: 'Chờ xác nhận',
  CONFIRMED: 'Đã xác nhận',
  CHECKED_IN: 'Đã tiếp đón',
  IN_PROGRESS: 'Đang khám',
  COMPLETED: 'Đã khám xong',
  CANCELLED: 'Đã hủy',
  NO_SHOW: 'Vắng mặt',
};

export const PRESCRIPTION_STATUS_LABELS: Record<string, string> = {
  ACTIVE: 'Chưa nhận thuốc',
  DISPENSED: 'Đã nhận thuốc',
  CANCELLED: 'Đã hủy',
};

export const INVOICE_STATUS_LABELS: Record<string, string> = {
  UNPAID: 'Chưa thanh toán',
  PAID: 'Đã thanh toán',
  CANCELLED: 'Đã hủy',
};

export const USAGE_ROUTE_LABELS: Record<string, string> = {
  UONG: 'Uống',
  TIEM: 'Tiêm',
  BOI: 'Bôi ngoài da',
  NHO: 'Nhỏ',
  DUNG_NGOAI: 'Dùng ngoài',
};

/** Chỉ định cận lâm sàng (xét nghiệm, chẩn đoán hình ảnh...) của một lượt khám. */
export interface PortalServiceOrder {
  id: string;
  orderCode: string;
  serviceName: string;
  priority?: string;
  status: string;
  results?: string;
  conclusion?: string;
  performedAt?: string;
  orderedAt?: string;
}

export const SERVICE_ORDER_STATUS_LABELS: Record<string, string> = {
  PENDING: 'Chờ thanh toán',
  PAID: 'Chờ thực hiện',
  PROCESSING: 'Đang thực hiện',
  COMPLETED: 'Đã có kết quả',
  CANCELLED: 'Đã hủy',
};

export interface PortalNotification {
  id: string;
  type: 'APPOINTMENT_BOOKED' | 'APPOINTMENT_REMINDER' | 'APPOINTMENT_CANCELLED' | string;
  title: string;
  message: string;
  appointmentId: string | null;
  read: boolean;
  createdAt: string;
}

export const NOTIFICATION_TYPE_LABELS: Record<string, string> = {
  APPOINTMENT_BOOKED: 'Xác nhận đặt lịch',
  APPOINTMENT_REMINDER: 'Nhắc lịch khám',
  APPOINTMENT_CANCELLED: 'Hủy lịch hẹn',
};

export const GENDER_LABELS: Record<string, string> = { MALE: 'Nam', FEMALE: 'Nữ', OTHER: 'Khác' };

const vnPhone = /^(0|\+84)[0-9]{9,10}$/;

export const profileUpdateSchema = z.object({
  phone: z.string().trim().regex(vnPhone, 'Số điện thoại không hợp lệ'),
  email: z.string().trim().email('Email không hợp lệ').max(100).optional().or(z.literal('')),
  address: z.string().trim().max(255, 'Tối đa 255 ký tự').optional().or(z.literal('')),
  emergencyContactName: z.string().trim().max(100, 'Tối đa 100 ký tự').optional().or(z.literal('')),
  emergencyContactPhone: z
    .string()
    .trim()
    .regex(/^$|^(0|\+84)[0-9]{9,10}$/, 'Số điện thoại không hợp lệ')
    .optional()
    .or(z.literal('')),
});
export type ProfileUpdateValues = z.infer<typeof profileUpdateSchema>;

const todayIso = () => new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' });

export const bookAppointmentSchema = z
  .object({
    specialtyId: z.string().min(1, 'Vui lòng chọn chuyên khoa'),
    doctorId: z.string().optional().or(z.literal('')),
    appointmentDate: z.string().min(1, 'Vui lòng chọn ngày khám'),
    appointmentTime: z.string().min(1, 'Vui lòng chọn giờ khám'),
    reason: z.string().trim().min(5, 'Mô tả tối thiểu 5 ký tự').max(500, 'Tối đa 500 ký tự'),
  })
  .superRefine((v, ctx) => {
    if (v.appointmentDate && v.appointmentDate < todayIso()) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['appointmentDate'], message: 'Ngày khám không được ở quá khứ' });
    }
    if (v.appointmentDate && new Date(`${v.appointmentDate}T00:00:00`).getDay() === 0) {
      ctx.addIssue({ code: z.ZodIssueCode.custom, path: ['appointmentDate'], message: 'Không nhận lịch trực tuyến vào Chủ nhật' });
    }
  });
export type BookAppointmentValues = z.infer<typeof bookAppointmentSchema>;

export const cancelAppointmentSchema = z.object({
  reason: z.string().trim().min(5, 'Lý do tối thiểu 5 ký tự').max(255, 'Tối đa 255 ký tự'),
});
export type CancelAppointmentValues = z.infer<typeof cancelAppointmentSchema>;

/** Khung giờ đặt lịch 07:00 - 16:30, mỗi 30 phút (khớp ràng buộc backend: 15 phút). */
export const BOOKING_SLOTS: string[] = (() => {
  const slots: string[] = [];
  for (let minutes = 7 * 60; minutes <= 16 * 60 + 30; minutes += 30) {
    if (minutes >= 11 * 60 + 30 && minutes < 13 * 60) continue; // nghỉ trưa
    slots.push(`${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`);
  }
  return slots;
})();

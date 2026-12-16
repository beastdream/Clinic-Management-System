import apiClient from '@/lib/axios';
import { ApiResponse } from '@/types/api';
import { QueueItem, QueuePriority, ReceptionPatient, RegisterPatientForm } from '@/types/reception';
import { AppointmentItem } from '@/services/appointmentService';

export interface WalkInPayload {
  patientId: string;
  specialtyId: string;
  doctorId?: string;
  reason?: string;
  priority: QueuePriority;
}

/** API quầy Tiếp đón: tra cứu / đăng ký bệnh nhân, check-in cấp số, tiếp nhận vãng lai, hàng chờ. */
export const receptionService = {
  searchPatients: async (keyword: string): Promise<ApiResponse<ReceptionPatient[]>> => {
    const res = await apiClient.get<ApiResponse<ReceptionPatient[]>>('/reception/patients', {
      params: { keyword },
    });
    return res.data;
  },

  registerPatient: async (form: RegisterPatientForm): Promise<ApiResponse<ReceptionPatient>> => {
    const res = await apiClient.post<ApiResponse<ReceptionPatient>>('/reception/patients', form);
    return res.data;
  },

  walkIn: async (payload: WalkInPayload): Promise<ApiResponse<AppointmentItem>> => {
    const res = await apiClient.post<ApiResponse<AppointmentItem>>('/reception/walk-in', payload);
    return res.data;
  },

  checkIn: async (appointmentId: string, priority: QueuePriority = 'NORMAL'): Promise<ApiResponse<AppointmentItem>> => {
    const res = await apiClient.patch<ApiResponse<AppointmentItem>>(`/appointments/${appointmentId}/check-in`, {
      priority,
    });
    return res.data;
  },

  getQueue: async (date?: string): Promise<ApiResponse<QueueItem[]>> => {
    const res = await apiClient.get<ApiResponse<QueueItem[]>>('/reception/queue', {
      params: date ? { date } : undefined,
    });
    return res.data;
  },
};

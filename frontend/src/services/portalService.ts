import apiClient from '@/lib/axios';
import { ApiResponse, PageResponse } from '@/types/api';
import type { AppointmentItem } from '@/services/appointmentService';
import type { Encounter, Prescription } from '@/types/clinical';
import type { Invoice } from '@/types/billing';
import type { PortalNotification, PortalProfile, PortalServiceOrder, PortalSummary } from '@/types/portal';

/**
 * Cổng bệnh nhân: không API nào gửi patientId - backend tự xác định bệnh nhân từ token đăng nhập.
 */
export const portalService = {
  getSummary: async () => (await apiClient.get<ApiResponse<PortalSummary>>('/portal/summary')).data,

  getProfile: async () => (await apiClient.get<ApiResponse<PortalProfile>>('/portal/profile')).data,

  updateProfile: async (payload: {
    phone: string;
    email?: string;
    address?: string;
    emergencyContactName?: string;
    emergencyContactPhone?: string;
  }) => (await apiClient.put<ApiResponse<PortalProfile>>('/portal/profile', payload)).data,

  getAppointments: async () => (await apiClient.get<ApiResponse<AppointmentItem[]>>('/portal/appointments')).data,

  bookAppointment: async (payload: {
    specialtyId: string;
    doctorId?: string;
    appointmentDate: string;
    appointmentTime: string;
    reason: string;
  }) => (await apiClient.post<ApiResponse<AppointmentItem>>('/portal/appointments', payload)).data,

  cancelAppointment: async (id: string, reason: string) =>
    (await apiClient.patch<ApiResponse<AppointmentItem>>(`/portal/appointments/${id}/cancel`, { reason })).data,

  getEncounters: async () => (await apiClient.get<ApiResponse<Encounter[]>>('/portal/encounters')).data,

  getEncounter: async (id: string) => (await apiClient.get<ApiResponse<Encounter>>(`/portal/encounters/${id}`)).data,

  getEncounterServiceOrders: async (id: string) =>
    (await apiClient.get<ApiResponse<PortalServiceOrder[]>>(`/portal/encounters/${id}/service-orders`)).data,

  getPrescriptions: async () => (await apiClient.get<ApiResponse<Prescription[]>>('/portal/prescriptions')).data,

  getInvoices: async (params: { status?: string; page?: number; size?: number }) =>
    (
      await apiClient.get<ApiResponse<PageResponse<Invoice>>>('/portal/invoices', {
        params: Object.fromEntries(Object.entries(params).filter(([, v]) => v !== undefined && v !== '')),
      })
    ).data,

  getInvoice: async (id: string) => (await apiClient.get<ApiResponse<Invoice>>(`/portal/invoices/${id}`)).data,

  getNotifications: async (params: { unreadOnly?: boolean; page?: number; size?: number }) =>
    (await apiClient.get<ApiResponse<PageResponse<PortalNotification>>>('/portal/notifications', { params })).data,

  getUnreadNotificationCount: async () =>
    (await apiClient.get<ApiResponse<{ unread: number }>>('/portal/notifications/unread-count')).data,

  markNotificationRead: async (id: string) =>
    (await apiClient.patch<ApiResponse<PortalNotification>>(`/portal/notifications/${id}/read`)).data,

  markAllNotificationsRead: async () =>
    (await apiClient.patch<ApiResponse<{ unread: number }>>('/portal/notifications/read-all')).data,
};

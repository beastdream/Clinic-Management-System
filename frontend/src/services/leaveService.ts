import apiClient from '@/lib/axios';
import { ApiResponse, PageResponse } from '@/types/api';
import { CreateLeaveFormValues, LeaveRequestItem, LeaveSummary } from '@/types/leave';

export const leaveService = {
  // ===== Staff APIs (Doctor, Receptionist, Cashier, Pharmacist) =====
  getMyRequests: async (params?: {
    status?: string;
    page?: number;
    size?: number;
  }): Promise<ApiResponse<PageResponse<LeaveRequestItem>>> => {
    const res = await apiClient.get<ApiResponse<PageResponse<LeaveRequestItem>>>(
      '/leave-requests/my',
      { params }
    );
    return res.data;
  },

  getMySummary: async (): Promise<ApiResponse<LeaveSummary>> => {
    const res = await apiClient.get<ApiResponse<LeaveSummary>>('/leave-requests/my/summary');
    return res.data;
  },

  createRequest: async (
    payload: CreateLeaveFormValues
  ): Promise<ApiResponse<LeaveRequestItem>> => {
    const res = await apiClient.post<ApiResponse<LeaveRequestItem>>('/leave-requests', {
      leaveType: payload.leaveType,
      startDate: payload.startDate,
      endDate: payload.endDate,
      reason: payload.reason.trim(),
      handoverNotes: payload.handoverNotes?.trim() || undefined,
    });
    return res.data;
  },

  cancelMyRequest: async (id: string): Promise<ApiResponse<LeaveRequestItem>> => {
    const res = await apiClient.patch<ApiResponse<LeaveRequestItem>>(
      `/leave-requests/${id}/cancel`
    );
    return res.data;
  },

  // ===== Admin Approval APIs =====
  getAdminRequests: async (params?: {
    status?: string;
    search?: string;
    page?: number;
    size?: number;
  }): Promise<ApiResponse<PageResponse<LeaveRequestItem>>> => {
    const res = await apiClient.get<ApiResponse<PageResponse<LeaveRequestItem>>>(
      '/admin/leave-requests',
      { params }
    );
    return res.data;
  },

  getAdminSummary: async (): Promise<ApiResponse<LeaveSummary>> => {
    const res = await apiClient.get<ApiResponse<LeaveSummary>>('/admin/leave-requests/summary');
    return res.data;
  },

  approveRequest: async (
    id: string,
    reviewNote?: string
  ): Promise<ApiResponse<LeaveRequestItem>> => {
    const res = await apiClient.post<ApiResponse<LeaveRequestItem>>(
      `/admin/leave-requests/${id}/approve`,
      { reviewNote: reviewNote?.trim() || undefined }
    );
    return res.data;
  },

  rejectRequest: async (
    id: string,
    reviewNote: string
  ): Promise<ApiResponse<LeaveRequestItem>> => {
    const res = await apiClient.post<ApiResponse<LeaveRequestItem>>(
      `/admin/leave-requests/${id}/reject`,
      { reviewNote: reviewNote.trim() }
    );
    return res.data;
  },
};

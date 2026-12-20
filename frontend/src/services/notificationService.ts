import apiClient from '@/lib/axios';
import { ApiResponse, PageResponse } from '@/types/api';

export interface UserNotificationItem {
  id: string;
  type: string;
  severity: 'INFO' | 'SUCCESS' | 'WARNING' | 'ERROR';
  title: string;
  message: string;
  actionUrl?: string | null;
  referenceId?: string | null;
  read: boolean;
  readAt?: string | null;
  createdAt: string;
}

export const notificationService = {
  getNotifications: async (
    page = 0,
    size = 15
  ): Promise<ApiResponse<PageResponse<UserNotificationItem>>> => {
    const res = await apiClient.get<ApiResponse<PageResponse<UserNotificationItem>>>(
      '/notifications',
      { params: { page, size } }
    );
    return res.data;
  },

  getUnreadCount: async (): Promise<ApiResponse<{ unreadCount: number }>> => {
    const res = await apiClient.get<ApiResponse<{ unreadCount: number }>>(
      '/notifications/unread-count'
    );
    return res.data;
  },

  markAsRead: async (id: string): Promise<ApiResponse<UserNotificationItem>> => {
    const res = await apiClient.patch<ApiResponse<UserNotificationItem>>(
      `/notifications/${id}/read`
    );
    return res.data;
  },

  markAllAsRead: async (): Promise<ApiResponse<{ updated: number }>> => {
    const res = await apiClient.patch<ApiResponse<{ updated: number }>>('/notifications/read-all');
    return res.data;
  },
};

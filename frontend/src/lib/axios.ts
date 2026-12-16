import axios, { AxiosError } from 'axios';
import { ApiError } from '@/types/api';

const baseURL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

export const apiClient = axios.create({
  baseURL,
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 15000,
});

// Request interceptor to attach JWT token
apiClient.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('access_token');
    if (token && config.headers) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// Response interceptor for unified error formatting
apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiError>) => {
    if (error.response) {
      // Server responded with error status
      const { status, data } = error.response;
      if (status === 401) {
        // Clear token if unauthorized
        localStorage.removeItem('access_token');
        localStorage.removeItem('user_info');
      }
      return Promise.reject(data || new Error(`Lỗi máy chủ (${status})`));
    } else if (error.request) {
      // Request made but no response received (Backend down, timeout or network error)
      const timedOut = error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT';
      return Promise.reject(
        new Error(
          timedOut
            ? 'Máy chủ phản hồi quá lâu. Dữ liệu có thể chưa được lưu — vui lòng tải lại để kiểm tra trước khi thao tác lại.'
            : 'Mất kết nối tới máy chủ. Vui lòng kiểm tra mạng hoặc liên hệ quản trị viên, rồi thử lại.'
        )
      );
    } else {
      return Promise.reject(error);
    }
  }
);

export default apiClient;

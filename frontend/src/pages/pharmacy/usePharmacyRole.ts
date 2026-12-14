import { authService } from '@/services/authService';

/** Dược sĩ được thao tác ghi; Admin chỉ được xem số liệu kho (theo ma trận RBAC). */
export const useIsPharmacist = (): boolean => {
  const roles = authService.getCurrentUser()?.roles ?? [];
  return roles.some((r) => r.toUpperCase().replace('ROLE_', '') === 'PHARMACIST');
};

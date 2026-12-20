import React, { Suspense, lazy } from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import { DashboardLayout } from '@/layouts/DashboardLayout';
import { AuthLayout } from '@/layouts/AuthLayout';
import { LoginPage } from '@/pages/auth/LoginPage';
import { RegisterPage } from '@/pages/auth/RegisterPage';
import { CheckEmailPage } from '@/pages/auth/CheckEmailPage';
import { VerifyEmailPage } from '@/pages/auth/VerifyEmailPage';
import { GoogleCompleteProfilePage } from '@/pages/auth/GoogleCompleteProfilePage';
import { HealthDashboardPage } from '@/pages/HealthDashboardPage';
import { RoleGuard } from '@/components/guard/RoleGuard';
import { LoadingCard } from '@/components/ui/LoadingSkeleton';

const PatientsPage = lazy(() => import('@/pages/PatientsPage').then((m) => ({ default: m.PatientsPage })));
const AppointmentsPage = lazy(() => import('@/pages/AppointmentsPage').then((m) => ({ default: m.AppointmentsPage })));
const ReceptionDeskPage = lazy(() =>
  import('@/pages/receptionist/ReceptionDeskPage').then((m) => ({ default: m.ReceptionDeskPage }))
);
const DoctorsPage = lazy(() => import('@/pages/DoctorsPage').then((m) => ({ default: m.DoctorsPage })));
const ClinicalEncountersPage = lazy(() =>
  import('@/pages/clinical/ClinicalEncountersPage').then((m) => ({ default: m.ClinicalEncountersPage }))
);
const BillingInvoicesPage = lazy(() =>
  import('@/pages/billing/BillingInvoicesPage').then((m) => ({ default: m.BillingInvoicesPage }))
);
const AdminSettingsPage = lazy(() =>
  import('@/pages/admin/AdminSettingsPage').then((m) => ({ default: m.AdminSettingsPage }))
);
const AdminMasterDataPage = lazy(() =>
  import('@/pages/admin/AdminMasterDataPage').then((m) => ({ default: m.AdminMasterDataPage }))
);
const AdminStaffPage = lazy(() =>
  import('@/pages/admin/AdminStaffPage').then((m) => ({ default: m.AdminStaffPage }))
);
const AdminAuditLogsPage = lazy(() =>
  import('@/pages/admin/AdminAuditLogsPage').then((m) => ({ default: m.AdminAuditLogsPage }))
);
const AdminReportsPage = lazy(() =>
  import('@/pages/admin/AdminReportsPage').then((m) => ({ default: m.AdminReportsPage }))
);
const AdminLeaveRequestsPage = lazy(() =>
  import('@/pages/admin/AdminLeaveRequestsPage').then((m) => ({ default: m.AdminLeaveRequestsPage }))
);
const StaffLeaveRequestsPage = lazy(() =>
  import('@/pages/staff/StaffLeaveRequestsPage').then((m) => ({ default: m.StaffLeaveRequestsPage }))
);
const PharmacyDashboard = lazy(() =>
  import('@/pages/pharmacy/PharmacyDashboard').then((m) => ({ default: m.PharmacyDashboard }))
);
const PharmacyMedicinesPage = lazy(() =>
  import('@/pages/pharmacy/PharmacyMedicinesPage').then((m) => ({ default: m.PharmacyMedicinesPage }))
);
const PharmacySuppliersPage = lazy(() =>
  import('@/pages/pharmacy/PharmacySuppliersPage').then((m) => ({ default: m.PharmacySuppliersPage }))
);
const PurchaseOrdersPage = lazy(() =>
  import('@/pages/pharmacy/PurchaseOrdersPage').then((m) => ({ default: m.PurchaseOrdersPage }))
);
const InventoryPage = lazy(() =>
  import('@/pages/pharmacy/InventoryPage').then((m) => ({ default: m.InventoryPage }))
);
const DispensingPage = lazy(() =>
  import('@/pages/pharmacy/DispensingPage').then((m) => ({ default: m.DispensingPage }))
);
const PortalHomePage = lazy(() =>
  import('@/pages/patient/PortalHomePage').then((m) => ({ default: m.PortalHomePage }))
);
const PortalAppointmentsPage = lazy(() =>
  import('@/pages/patient/PortalAppointmentsPage').then((m) => ({ default: m.PortalAppointmentsPage }))
);
const PortalRecordsPage = lazy(() =>
  import('@/pages/patient/PortalRecordsPage').then((m) => ({ default: m.PortalRecordsPage }))
);
const PortalPrescriptionsPage = lazy(() =>
  import('@/pages/patient/PortalPrescriptionsPage').then((m) => ({ default: m.PortalPrescriptionsPage }))
);
const PortalInvoicesPage = lazy(() =>
  import('@/pages/patient/PortalInvoicesPage').then((m) => ({ default: m.PortalInvoicesPage }))
);
const PortalProfilePage = lazy(() =>
  import('@/pages/patient/PortalProfilePage').then((m) => ({ default: m.PortalProfilePage }))
);
const PortalNotificationsPage = lazy(() =>
  import('@/pages/patient/PortalNotificationsPage').then((m) => ({ default: m.PortalNotificationsPage }))
);

const PageFallback = (
  <div className="p-4">
    <LoadingCard />
  </div>
);

/** Dược sĩ thao tác; Admin chỉ xem (backend chặn ghi bằng @PreAuthorize hasRole('PHARMACIST')). */
const PHARMACY_ROLES = ['ROLE_PHARMACIST', 'ROLE_ADMIN'];
const PHARMACY_DENIED = 'Chỉ Dược sĩ (và Quản trị viên ở chế độ chỉ xem) mới được truy cập phân hệ Dược & Kho thuốc.';

const pharmacyRoute = (path: string, page: React.ReactNode) => (
  <Route
    path={path}
    element={
      <RoleGuard allowedRoles={PHARMACY_ROLES} deniedMessage={PHARMACY_DENIED}>
        {page}
      </RoleGuard>
    }
  />
);

const portalRoute = (path: string, page: React.ReactNode) => (
  <Route
    path={path}
    element={
      <RoleGuard allowedRoles={['ROLE_PATIENT']} deniedMessage="Trang này chỉ dành cho bệnh nhân đã đăng ký tài khoản cổng thông tin.">
        {page}
      </RoleGuard>
    }
  />
);

export const AppRoutes: React.FC = () => {
  return (
    <Suspense fallback={PageFallback}>
    <Routes>
      <Route element={<AuthLayout />}>
        <Route path="login" element={<LoginPage />} />
        <Route path="register" element={<RegisterPage />} />
        <Route path="register/check-email" element={<CheckEmailPage />} />
        <Route path="register/google" element={<GoogleCompleteProfilePage />} />
      </Route>
      <Route element={<AuthLayout redirectIfAuthenticated={false} />}>
        <Route path="verify-email" element={<VerifyEmailPage />} />
      </Route>

      <Route path="/" element={<DashboardLayout />}>
        {/* Dashboard / Trang chủ: ai cũng truy cập được */}
        <Route index element={<HealthDashboardPage />} />

        {/* Quản lý hồ sơ bệnh nhân: CHỈ CHO PHÉP BÁC SĨ (Admin bị loại bỏ theo quy định bảo mật) */}
        <Route
          path="patients"
          element={
            <RoleGuard
              allowedRoles={['ROLE_DOCTOR']}
              deniedMessage="Chỉ có Bác sĩ phụ trách mới được phép truy cập và xem hồ sơ bệnh nhân. Quản trị viên (ADMIN) và các vai trò khác không có quyền xem hồ sơ bệnh nhân theo quy tắc bảo mật y tế."
            >
              <PatientsPage />
            </RoleGuard>
          }
        />

        {/* Tiếp đón tại quầy: tra cứu / tạo hồ sơ, check-in, cấp số thứ tự, hàng chờ - CHỈ TIẾP TÂN */}
        <Route
          path="reception"
          element={
            <RoleGuard allowedRoles={['ROLE_RECEPTIONIST']}>
              <ReceptionDeskPage />
            </RoleGuard>
          }
        />

        {/* Lịch hẹn & tiếp đón: CHỈ TIẾP TÂN (Quản trị viên không thao tác nghiệp vụ tiếp đón) */}
        <Route
          path="appointments"
          element={
            <RoleGuard allowedRoles={['ROLE_RECEPTIONIST']}>
              <AppointmentsPage />
            </RoleGuard>
          }
        />

        {/* Danh sách bác sĩ & chuyên khoa: Mọi vai trò nội bộ */}
        <Route
          path="doctors"
          element={
            <RoleGuard allowedRoles={['ROLE_ADMIN', 'ROLE_DOCTOR', 'ROLE_RECEPTIONIST', 'ROLE_CASHIER']}>
              <DoctorsPage />
            </RoleGuard>
          }
        />

        {/* Khám bệnh lâm sàng: CHỈ BÁC SĨ (Admin bị chặn theo nguyên tắc Clinical Privacy) */}
        <Route
          path="clinical"
          element={
            <RoleGuard
              allowedRoles={['ROLE_DOCTOR']}
              deniedMessage="Chỉ có Bác sĩ phụ trách mới được phép truy cập và ghi nhận bệnh án lâm sàng. Quản trị viên (ADMIN) và các vai trò khác bị giới hạn theo quy định bảo mật hồ sơ y tế (Clinical Privacy Rule)."
            >
              <ClinicalEncountersPage />
            </RoleGuard>
          }
        />

        {/* Cài đặt & quản trị hệ thống: CHỈ ADMIN */}
        <Route
          path="admin/settings"
          element={
            <RoleGuard
              allowedRoles={['ROLE_ADMIN']}
              deniedMessage="Chỉ có Quản trị viên (ADMIN) mới có quyền truy cập trang Cài đặt & Quản lý tài khoản hệ thống."
            >
              <AdminSettingsPage />
            </RoleGuard>
          }
        />

        {/* Danh mục dùng chung: CHỈ ADMIN */}
        <Route
          path="admin/master-data"
          element={
            <RoleGuard
              allowedRoles={['ROLE_ADMIN']}
              deniedMessage="Chỉ có Quản trị viên (ADMIN) mới có quyền quản lý Danh mục dùng chung."
            >
              <AdminMasterDataPage />
            </RoleGuard>
          }
        />

        {/* Quản lý hồ sơ nhân sự & phân vai trò: CHỈ ADMIN */}
        <Route
          path="admin/staff"
          element={
            <RoleGuard
              allowedRoles={['ROLE_ADMIN']}
              deniedMessage="Chỉ có Quản trị viên (ADMIN) mới có quyền quản lý Nhân sự & Phân quyền vai trò."
            >
              <AdminStaffPage />
            </RoleGuard>
          }
        />

        {/* Đơn xin nghỉ phép nhân sự: Bác sĩ, Tiếp tân, Thu ngân, Dược sĩ */}
        <Route
          path="leave-requests"
          element={
            <RoleGuard
              allowedRoles={['ROLE_DOCTOR', 'ROLE_RECEPTIONIST', 'ROLE_CASHIER', 'ROLE_PHARMACIST']}
              deniedMessage="Chỉ nhân sự phòng khám (Bác sĩ, Tiếp tân, Thu ngân, Dược sĩ) mới được gửi đơn xin nghỉ phép."
            >
              <StaffLeaveRequestsPage />
            </RoleGuard>
          }
        />

        {/* Phê duyệt đơn nghỉ phép: CHỈ ADMIN */}
        <Route
          path="admin/leave-requests"
          element={
            <RoleGuard
              allowedRoles={['ROLE_ADMIN']}
              deniedMessage="Chỉ Quản trị viên (ADMIN) mới có quyền phê duyệt hoặc từ chối đơn xin nghỉ phép."
            >
              <AdminLeaveRequestsPage />
            </RoleGuard>
          }
        />

        {/* Nhật ký kiểm toán & an toàn: CHỈ ADMIN */}
        <Route
          path="admin/audit-logs"
          element={
            <RoleGuard
              allowedRoles={['ROLE_ADMIN']}
              deniedMessage="Chỉ có Quản trị viên (ADMIN) mới có quyền xem Nhật ký kiểm toán hệ thống."
            >
              <AdminAuditLogsPage />
            </RoleGuard>
          }
        />

        {/* Báo cáo thống kê quản trị: CHỈ ADMIN */}
        <Route
          path="admin/reports"
          element={
            <RoleGuard
              allowedRoles={['ROLE_ADMIN']}
              deniedMessage="Chỉ có Quản trị viên (ADMIN) mới có quyền xem Báo cáo thống kê quản trị."
            >
              <AdminReportsPage />
            </RoleGuard>
          }
        />

        {/* Thu ngân & viện phí: CHỈ Thu ngân & Tiếp tân (Admin không thao tác viện phí trực tiếp) */}
        <Route
          path="billing"
          element={
            <RoleGuard
              allowedRoles={['ROLE_CASHIER', 'ROLE_RECEPTIONIST']}
              deniedMessage="Chỉ Thu ngân hoặc Tiếp tân mới được truy cập quầy Thu ngân & Viện phí."
            >
              <BillingInvoicesPage />
            </RoleGuard>
          }
        />

        {/* Dược & Kho thuốc */}
        {pharmacyRoute('pharmacy', <PharmacyDashboard />)}
        {pharmacyRoute('pharmacy/medicines', <PharmacyMedicinesPage />)}
        {pharmacyRoute('pharmacy/suppliers', <PharmacySuppliersPage />)}
        {pharmacyRoute('pharmacy/purchase-orders', <PurchaseOrdersPage />)}
        {pharmacyRoute('pharmacy/inventory', <InventoryPage />)}
        {/* Cấp phát thuốc: CHỈ DƯỢC SĨ (có chẩn đoán & dị ứng của bệnh nhân -> Admin không được xem) */}
        <Route
          path="pharmacy/dispensing"
          element={
            <RoleGuard
              allowedRoles={['ROLE_PHARMACIST']}
              deniedMessage="Chỉ Dược sĩ mới được truy cập quầy cấp phát thuốc (màn hình có thông tin chẩn đoán và dị ứng của bệnh nhân)."
            >
              <DispensingPage />
            </RoleGuard>
          }
        />

        {/* Cổng thông tin bệnh nhân */}
        {portalRoute('portal', <PortalHomePage />)}
        {portalRoute('portal/appointments', <PortalAppointmentsPage />)}
        {portalRoute('portal/records', <PortalRecordsPage />)}
        {portalRoute('portal/prescriptions', <PortalPrescriptionsPage />)}
        {portalRoute('portal/invoices', <PortalInvoicesPage />)}
        {portalRoute('portal/profile', <PortalProfilePage />)}
        {portalRoute('portal/notifications', <PortalNotificationsPage />)}

        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
    </Suspense>
  );
};

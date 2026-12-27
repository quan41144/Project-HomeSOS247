import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { APP_TARGET } from '@/config/env';
import { useAuth } from '@/contexts/AuthContext';
import { ProtectedRoute, getHomePathByRole } from './ProtectedRoute';
import { CustomerLayout } from '@/layouts/CustomerLayout';
import { StaffLayout } from '@/layouts/StaffLayout';
import { AdminLayout } from '@/layouts/AdminLayout';
import { LoginPage } from '@/pages/auth/LoginPage';
import { RegisterPage } from '@/pages/auth/RegisterPage';
import { VerifyEmailPage } from '@/pages/auth/VerifyEmailPage';
import { ChangePasswordPage } from '@/pages/auth/ChangePasswordPage';
import { CustomerHomePage } from '@/pages/customer/CustomerHomePage';
import { AddressesPage } from '@/pages/customer/AddressesPage';
import { ConsentsPage } from '@/pages/privacy/ConsentsPage';
import { ConsentHistoryPage } from '@/pages/privacy/ConsentHistoryPage';
import { AccountPage } from '@/pages/account/AccountPage';
import { StaffShiftsPage } from '@/pages/staff/StaffShiftsPage';
import { StaffProfileSetupPage } from '@/pages/staff/StaffProfileSetupPage';
import { StaffOnboardingGuard } from './StaffOnboardingGuard';
import { AdminStaffPage } from '@/pages/admin/AdminStaffPage';
import { AdminSessionsPage } from '@/pages/admin/AdminSessionsPage';

function PlaceholderView({ title }: { title: string }) {
  return (
    <div className="p-4">
      <div className="rounded-xl border border-dashed border-slate-300 bg-white p-6 text-center text-sm text-slate-600">
        <p className="font-semibold text-slate-900">{title}</p>
        <p className="mt-1 text-xs text-slate-500">Sẽ lắp ở Sprint tiếp theo</p>
      </div>
    </div>
  );
}

function RootRedirect() {
  const { user, isLoading } = useAuth();
  if (isLoading) return null;
  if (!user) return <Navigate to="/login" replace />;
  return <Navigate to={getHomePathByRole(user.role)} replace />;
}

export function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<RootRedirect />} />
        <Route path="/login" element={<LoginPage />} />

        {APP_TARGET === 'mobile' && <Route path="/register" element={<RegisterPage />} />}
        {APP_TARGET === 'mobile' && <Route path="/verify-email" element={<VerifyEmailPage />} />}

        <Route element={<ProtectedRoute />}>
          <Route path="/change-password" element={<ChangePasswordPage />} />
        </Route>

        {APP_TARGET === 'mobile' && (
          <>
            <Route element={<ProtectedRoute allowedRoles={['CUSTOMER']} />}>
              <Route path="/customer" element={<CustomerLayout />}>
                <Route index element={<CustomerHomePage />} />
                <Route path="addresses" element={<AddressesPage />} />
                <Route path="consents" element={<ConsentsPage />} />
                <Route path="consents/history" element={<ConsentHistoryPage />} />
                <Route path="account" element={<AccountPage />} />
              </Route>
            </Route>

            <Route element={<ProtectedRoute allowedRoles={['STAFF']} />}>
              <Route path="/staff/profile-setup" element={<StaffProfileSetupPage />} />

              <Route element={<StaffOnboardingGuard />}>
                <Route path="/staff" element={<StaffLayout />}>
                  <Route index element={<StaffShiftsPage />} />
                  <Route path="checkin" element={<PlaceholderView title="Check-in ca trực Selfie" />} />
                  <Route path="consents" element={<ConsentsPage />} />
                  <Route path="consents/history" element={<ConsentHistoryPage />} />
                  <Route path="account" element={<AccountPage />} />
                </Route>
              </Route>
            </Route>
          </>
        )}

        {APP_TARGET === 'admin' && (
          <Route element={<ProtectedRoute allowedRoles={['ADMIN']} />}>
            <Route path="/admin" element={<AdminLayout />}>
              <Route index element={<Navigate to="/admin/staff" replace />} />
              <Route path="staff" element={<AdminStaffPage />} />
              <Route path="kyc" element={<PlaceholderView title="Duyệt hồ sơ CCCD" />} />
              <Route path="zones" element={<PlaceholderView title="Quản lý khu vực Hà Nội" />} />
              <Route path="shifts" element={<PlaceholderView title="Quản lý ca trực 24/7" />} />
              <Route path="sessions" element={<AdminSessionsPage />} />
            </Route>
          </Route>
        )}

        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}

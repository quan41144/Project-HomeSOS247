import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { APP_TARGET } from '@/config/env';
import { useAuth } from '@/hooks/useAuth';
import { getHomePathByRole } from '@/lib/routes';
import { ProtectedRoute } from './ProtectedRoute';
import { CustomerLayout } from '@/layouts/CustomerLayout';
import { StaffLayout } from '@/layouts/StaffLayout';
import { AdminLayout } from '@/layouts/AdminLayout';
import { FeaturePlaceholder } from '@/components/layout/FeaturePlaceholder';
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
                  <Route
                    path="checkin"
                    element={
                      <FeaturePlaceholder
                        title="Check-in ca trực"
                        description="Check-in Selfie đầu ca và GPS một lần khi tới cửa sẽ được lắp ở sprint vận hành hiện trường."
                      />
                    }
                  />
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
              <Route path="sessions" element={<AdminSessionsPage />} />
            </Route>
          </Route>
        )}

        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}

import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './auth.jsx';
import Layout from './components/Layout.jsx';
import AuditPage from './pages/AuditPage.jsx';
import DashboardPage from './pages/DashboardPage.jsx';
import EmployeesPage from './pages/EmployeesPage.jsx';
import LoginPage from './pages/LoginPage.jsx';
import ParticipantPage from './pages/ParticipantPage.jsx';
import QuestionBankPage from './pages/QuestionBankPage.jsx';
import ReportsPage from './pages/ReportsPage.jsx';
import ResetPasswordPage from './pages/ResetPasswordPage.jsx';
import SettingsPage from './pages/SettingsPage.jsx';
import TrainingDetailPage from './pages/TrainingDetailPage.jsx';
import TrainingFormPage from './pages/TrainingFormPage.jsx';
import TrainingTypesPage from './pages/TrainingTypesPage.jsx';
import TrainingsPage from './pages/TrainingsPage.jsx';

function RequireAuth({ children }) {
  const { isAuthenticated } = useAuth();
  const location = useLocation();
  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }
  return children;
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />
      <Route path="/participant/:token" element={<ParticipantPage />} />
      <Route
        element={(
          <RequireAuth>
            <Layout />
          </RequireAuth>
        )}
      >
        <Route path="/dashboard" element={<DashboardPage />} />
        <Route path="/trainings" element={<TrainingsPage />} />
        <Route path="/trainings/new" element={<TrainingFormPage />} />
        <Route path="/trainings/:id" element={<TrainingDetailPage />} />
        <Route path="/trainings/:id/edit" element={<TrainingFormPage />} />
        <Route path="/question-bank" element={<QuestionBankPage />} />
        <Route path="/employees" element={<EmployeesPage />} />
        <Route path="/training-types" element={<TrainingTypesPage />} />
        <Route path="/reports" element={<ReportsPage />} />
        <Route path="/audit" element={<AuditPage />} />
        <Route path="/settings" element={<SettingsPage />} />
      </Route>
      <Route path="/" element={<Navigate to="/dashboard" replace />} />
      <Route path="*" element={<Navigate to="/dashboard" replace />} />
    </Routes>
  );
}

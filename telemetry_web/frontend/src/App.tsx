import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router'
import { AuthProvider } from './auth/AuthProvider'
import { useAuth } from './auth/authContext'
import { Layout } from './components/Layout'
import { ComparePage } from './pages/ComparePage'
import { DevicePage } from './pages/DevicePage'
import { DevicesPage } from './pages/DevicesPage'
import { LoginPage } from './pages/LoginPage'
import { RegisterPage } from './pages/RegisterPage'
import { RunPage } from './pages/RunPage'

interface ReturnState {
  from?: { pathname: string; search: string }
}

export function AppRoutes() {
  const { user, checking } = useAuth()
  const location = useLocation()

  if (checking) {
    return <p className="muted login">Loading…</p>
  }

  if (!user) {
    return (
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="*" element={<Navigate to="/login" replace state={{ from: location } satisfies ReturnState} />} />
      </Routes>
    )
  }

  const from = (location.state as ReturnState | null)?.from
  const afterLogin = from ? from.pathname + from.search : '/devices'

  return (
    <Routes>
      <Route path="/login" element={<Navigate to={afterLogin} replace />} />
      <Route path="/register" element={<Navigate to="/devices" replace />} />
      <Route element={<Layout />}>
        <Route path="/devices" element={<DevicesPage />} />
        <Route path="/devices/:deviceId" element={<DevicePage />} />
        <Route path="/runs/:runId" element={<RunPage />} />
        <Route path="/compare" element={<ComparePage />} />
        <Route path="*" element={<Navigate to="/devices" replace />} />
      </Route>
    </Routes>
  )
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <AppRoutes />
      </BrowserRouter>
    </AuthProvider>
  )
}

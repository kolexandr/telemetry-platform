import { NavLink, Outlet } from 'react-router'
import { useAuth } from '../auth/authContext'

export function Layout() {
  const { user, logout } = useAuth()
  return (
    <>
      <header className="topbar">
        <strong>Telemetry</strong>
        <nav>
          <NavLink to="/devices">Devices</NavLink>
          <NavLink to="/compare">Compare runs</NavLink>
        </nav>
        <span className="spacer" />
        <span className="muted">{user?.email}</span>
        <button type="button" onClick={() => void logout()}>
          Log out
        </button>
      </header>
      <main>
        <Outlet />
      </main>
    </>
  )
}

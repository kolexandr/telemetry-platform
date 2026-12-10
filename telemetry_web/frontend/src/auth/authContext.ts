import { createContext, useContext } from 'react'
import type { ApiClient, Credentials } from '../api'

export interface AuthState {
  client: ApiClient | null
  username: string | null
  login(credentials: Credentials): Promise<void>
  logout(): void
}

export const AuthContext = createContext<AuthState | null>(null)

export function useAuth(): AuthState {
  const auth = useContext(AuthContext)
  if (!auth) throw new Error('useAuth must be used inside AuthProvider')
  return auth
}

export function useClient(): ApiClient {
  const { client } = useAuth()
  if (!client) throw new Error('Not logged in')
  return client
}

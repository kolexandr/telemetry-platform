import { createContext, useContext } from 'react'
import type { ApiClient, User } from '../api'

export interface AuthState {
  client: ApiClient
  user: User | null
  checking: boolean
  login(email: string, password: string): Promise<void>
  register(email: string, password: string): Promise<void>
  logout(): Promise<void>
}

export const AuthContext = createContext<AuthState | null>(null)

export function useAuth(): AuthState {
  const auth = useContext(AuthContext)
  if (!auth) throw new Error('useAuth must be used inside AuthProvider')
  return auth
}

export function useClient(): ApiClient {
  return useAuth().client
}

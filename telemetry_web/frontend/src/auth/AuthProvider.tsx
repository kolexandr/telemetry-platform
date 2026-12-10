import { useCallback, useMemo, useState, type ReactNode } from 'react'
import { apiBaseUrl, createApiClient, type ApiClient, type Credentials } from '../api'
import { AuthContext, type AuthState } from './authContext'

interface Props {
  children: ReactNode
  baseUrl?: string
  fetchImpl?: typeof fetch
}

export function AuthProvider({ children, baseUrl = apiBaseUrl, fetchImpl }: Props) {
  const [session, setSession] = useState<{ client: ApiClient; username: string } | null>(null)

  const login = useCallback(
    async (credentials: Credentials) => {
      const client = createApiClient(baseUrl, credentials, fetchImpl)
      await client.listDevices(0, 1)
      setSession({ client, username: credentials.username })
    },
    [baseUrl, fetchImpl],
  )

  const logout = useCallback(() => setSession(null), [])

  const value = useMemo<AuthState>(
    () => ({ client: session?.client ?? null, username: session?.username ?? null, login, logout }),
    [session, login, logout],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

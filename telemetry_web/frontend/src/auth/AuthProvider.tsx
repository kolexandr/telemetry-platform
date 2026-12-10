import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { apiBaseUrl, createApiClient, type User } from '../api'
import { AuthContext, type AuthState } from './authContext'

interface Props {
  children: ReactNode
  baseUrl?: string
  fetchImpl?: typeof fetch
}

export function AuthProvider({ children, baseUrl = apiBaseUrl, fetchImpl }: Props) {
  const [user, setUser] = useState<User | null>(null)
  const [checking, setChecking] = useState(true)

  const client = useMemo(
    () => createApiClient(baseUrl, { fetchImpl, onUnauthorized: () => setUser(null) }),
    [baseUrl, fetchImpl],
  )

  useEffect(() => {
    let active = true
    client
      .me()
      .then((me) => active && setUser(me))
      .catch(() => active && setUser(null))
      .finally(() => active && setChecking(false))
    return () => {
      active = false
    }
  }, [client])

  const login = useCallback(
    async (email: string, password: string) => {
      setUser(await client.login(email, password))
    },
    [client],
  )

  const register = useCallback(
    async (email: string, password: string) => {
      await client.register(email, password)
      setUser(await client.login(email, password))
    },
    [client],
  )

  const logout = useCallback(async () => {
    try {
      await client.logout()
    } finally {
      setUser(null)
    }
  }, [client])

  const value = useMemo<AuthState>(
    () => ({ client, user, checking, login, register, logout }),
    [client, user, checking, login, register, logout],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

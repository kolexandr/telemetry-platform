import { useCallback, useEffect, useState } from 'react'

export interface AsyncState<T> {
  data: T | undefined
  error: Error | undefined
  loading: boolean
  reload(): void
}

interface Result<T> {
  key: readonly unknown[]
  data?: T
  error?: Error
}

export function useAsync<T>(load: () => Promise<T>, deps: readonly unknown[]): AsyncState<T> {
  const [version, setVersion] = useState(0)
  const [result, setResult] = useState<Result<T> | undefined>()
  const key = [...deps, version]

  useEffect(() => {
    let active = true
    load().then(
      (data) => active && setResult({ key, data }),
      (error: unknown) =>
        active && setResult({ key, error: error instanceof Error ? error : new Error(String(error)) }),
    )
    return () => {
      active = false
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, key)

  const reload = useCallback(() => setVersion((v) => v + 1), [])
  const current = result !== undefined && sameKey(result.key, key)
  return {
    data: result?.data,
    error: current ? result.error : undefined,
    loading: !current,
    reload,
  }
}

function sameKey(a: readonly unknown[], b: readonly unknown[]): boolean {
  return a.length === b.length && a.every((value, i) => Object.is(value, b[i]))
}

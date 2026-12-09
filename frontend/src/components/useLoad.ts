import { useEffect, useState } from 'react'
import type { ApiError } from '../api/users'

/** Runs `load` whenever it changes and keeps the latest result or error; give a stable function (useCallback). */
export function useLoad<T>(load: (signal: AbortSignal) => Promise<T>) {
  const [data, setData] = useState<T | null>(null)
  const [error, setError] = useState<ApiError | null>(null)

  useEffect(() => {
    const ctrl = new AbortController()
    load(ctrl.signal)
      .then((res) => {
        setData(res)
        setError(null)
      })
      .catch((e: ApiError) => e.name !== 'AbortError' && setError(e))
    return () => ctrl.abort()
  }, [load])

  return { data, setData, error }
}

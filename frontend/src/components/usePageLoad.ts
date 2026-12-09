import { useEffect, useState } from 'react'
import type { Page } from '../api/users'

/** Runs `load` whenever it changes and keeps the latest page or error; give a stable function (useCallback). */
export function usePageLoad<T>(load: (signal: AbortSignal) => Promise<Page<T>>) {
  const [data, setData] = useState<Page<T> | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const ctrl = new AbortController()
    load(ctrl.signal)
      .then((res) => {
        setData(res)
        setError(null)
      })
      .catch((e: Error) => e.name !== 'AbortError' && setError(e.message))
    return () => ctrl.abort()
  }, [load])

  return { data, setData, error }
}

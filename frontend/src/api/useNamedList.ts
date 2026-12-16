import { useEffect, useState } from 'react'

/** Loads a list of named records once per page and offers them as select options. */
export function useNamedList<T extends { id: number; name: string }>(load: (signal: AbortSignal) => Promise<T[]>, what: string) {
  const [list, setList] = useState<T[] | null>(null)
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    const ctrl = new AbortController()
    load(ctrl.signal)
      .then(setList)
      .catch((e: Error) => e.name !== 'AbortError' && setFailed(true))
    return () => ctrl.abort()
  }, [load])

  const options: [string, string][] = (list ?? []).map((item) => [String(item.id), item.name])
  return { list, options, error: failed ? `Could not load ${what}.` : undefined }
}

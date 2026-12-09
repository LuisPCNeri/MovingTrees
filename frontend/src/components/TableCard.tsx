import { useEffect, useId, useState, type ReactNode } from 'react'
import { Pager } from './Pager'
import { Table } from './Table'
import type { Page } from '../api/users'

interface Props<T> {
  title: string
  columns: string[]
  /** loads one page; give a stable function (useCallback) so it only reloads when its inputs change */
  load: (signal: AbortSignal) => Promise<Page<T>>
  /** shown when the page has no rows */
  empty: string
  onPage: (page: number) => void
  /** one <tr> per item */
  row: (item: T) => ReactNode
}

/** A titled card with a paged table, its record count, and the loading, empty and error states. */
export function TableCard<T>({ title, columns, load, empty, onPage, row }: Props<T>) {
  const heading = useId()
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

  return (
    <section aria-labelledby={heading} className="mt-7 rounded-xl border border-slate-200 bg-white shadow-sm">
      <div className="flex items-center justify-between px-5 py-5">
        <h2 id={heading} className="text-lg font-semibold">
          {title}
        </h2>
        {data && <span className="text-xs text-slate-500">{data.totalElements} records</span>}
      </div>

      {error ? (
        <p role="alert" className="px-5 pb-6 text-sm text-red-700">
          {error}
        </p>
      ) : !data ? (
        <p className="px-5 pb-6 text-sm text-slate-500">Loading…</p>
      ) : data.content.length === 0 ? (
        <p className="px-5 pb-6 text-sm text-slate-500">{empty}</p>
      ) : (
        <>
          <Table columns={columns}>{data.content.map(row)}</Table>
          <Pager data={data} onPage={onPage} />
        </>
      )}
    </section>
  )
}

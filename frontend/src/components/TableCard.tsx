import { useId, type ReactNode } from 'react'
import { Pager } from './Pager'
import { Table } from './Table'
import { useLoad } from './useLoad'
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
  const { data, error } = useLoad(load)

  return (
    <section aria-labelledby={heading} className="card mt-7 overflow-hidden">
      <div className="flex items-center justify-between gap-4 px-5 py-5 sm:px-6">
        <h2 id={heading} className="text-xl">
          {title}
        </h2>
        {data && <span className="chip border border-line/80 bg-canvas/70 text-slate-600">{data.totalElements} records</span>}
      </div>

      {error ? (
        <p role="alert" className="border-t border-line/60 px-5 py-6 text-sm text-red-700 sm:px-6">
          {error.message}
        </p>
      ) : !data ? (
        <div className="border-t border-line/60 px-5 py-10 sm:px-6">
          <div className="flex items-center gap-3 text-sm text-slate-500">
            <span className="size-2 animate-pulse rounded-full bg-brand/60" aria-hidden />
            Loading…
          </div>
        </div>
      ) : data.content.length === 0 ? (
        <p className="border-t border-line/60 px-5 py-10 text-sm text-slate-500 sm:px-6">{empty}</p>
      ) : (
        <>
          <Table columns={columns}>{data.content.map(row)}</Table>
          <Pager data={data} onPage={onPage} />
        </>
      )}
    </section>
  )
}

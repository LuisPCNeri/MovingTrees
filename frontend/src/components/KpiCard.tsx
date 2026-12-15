import type { ReactNode } from 'react'

export const CARD = 'rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

/** A labelled headline figure, with optional context below it. */
export function KpiCard({ label, value, children }: { label: string; value: string; children?: ReactNode }) {
  return (
    <div className={CARD}>
      <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">{label}</p>
      <p className="mt-2 text-3xl font-semibold text-slate-900">{value}</p>
      {children}
    </div>
  )
}

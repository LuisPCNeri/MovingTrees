import { useId, type ReactNode } from 'react'
import type { Vehicle } from '../api/vehicles'

/** Vehicle summary with its battery; `badge` goes top right, `children` at the bottom. */
export function VehicleCard({ vehicle: v, badge, children }: { vehicle: Vehicle; badge?: ReactNode; children?: ReactNode }) {
  const id = useId()
  return (
    <article aria-labelledby={id} className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6">
      <div className="flex items-start justify-between gap-3">
        <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">
          {v.type} · {v.code}
        </p>
        {badge}
      </div>
      <h2 id={id} className="mt-2 text-xl font-semibold">
        {v.name}
      </h2>
      <p className="mt-2 text-sm text-slate-600">{v.hubName}</p>
      <p className="mt-4 flex gap-4 text-sm text-slate-700">
        <span>{v.batteryPercent}% battery</span>
        <span>{v.rangeKm} km</span>
        <span>{v.payloadKg} kg</span>
      </p>
      <div role="meter" aria-label="Battery" aria-valuenow={v.batteryPercent} className="mt-4 h-2 rounded-full bg-slate-200">
        <div className="h-full rounded-full bg-brand" style={{ width: `${v.batteryPercent}%` }} />
      </div>
      {children}
    </article>
  )
}

import { useId, type ReactNode } from 'react'
import { ArrowRight } from 'lucide-react'
import type { Vehicle } from '../api/vehicles'

/** Vehicle summary with its battery; `badge` goes top right, `children` at the bottom. */
export function VehicleCard({ vehicle: v, badge, children }: { vehicle: Vehicle; badge?: ReactNode; children?: ReactNode }) {
  const id = useId()
  return (
    <article aria-labelledby={id} className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6">
      <div className="flex items-start justify-between gap-3">
        <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">{[v.type, v.code].filter(Boolean).join(' · ')}</p>
        {badge}
      </div>
      <h2 id={id} className="mt-2 text-xl font-semibold">
        {v.name}
      </h2>
      <p className="mt-2 text-sm text-slate-600">{v.hubName}</p>
      <p className="mt-4 flex gap-4 text-sm text-slate-700">
        <span>{v.batteryPercent === null ? 'Battery unknown' : `${Math.round(v.batteryPercent)}% battery`}</span>
        <span>{v.rangeKm} km</span>
        <span>{v.payloadKg} kg</span>
      </p>
      {v.batteryPercent !== null && (
        <div role="meter" aria-label="Battery" aria-valuenow={v.batteryPercent} className="mt-4 h-2 rounded-full bg-slate-200">
          <div className="h-full rounded-full bg-brand" style={{ width: `${v.batteryPercent}%` }} />
        </div>
      )}
      {children}
    </article>
  )
}

/** "Reserve …" link to the vehicle's reservation page, for the bottom of a VehicleCard. */
export function ReserveLink({ vehicleId, children }: { vehicleId: number; children: ReactNode }) {
  return (
    <a
      href={`/vehicles/${vehicleId}/reserve`}
      className="mt-5 inline-flex items-center gap-1.5 text-sm font-semibold text-brand hover:underline"
    >
      {children}
      <ArrowRight className="size-4" aria-hidden />
    </a>
  )
}

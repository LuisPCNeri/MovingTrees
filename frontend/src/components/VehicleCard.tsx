import { useId, type ReactNode } from 'react'
import { ArrowRight, BatteryCharging, Gauge, Weight } from 'lucide-react'
import type { Vehicle } from '../api/vehicles'

/** Vehicle summary with its battery; `badge` goes top right, `children` at the bottom. */
export function VehicleCard({ vehicle: v, badge, children }: { vehicle: Vehicle; badge?: ReactNode; children?: ReactNode }) {
  const id = useId()
  return (
    <article aria-labelledby={id} className="card card-hover group relative overflow-hidden p-5 sm:p-6">
      <span aria-hidden className="absolute inset-x-0 top-0 h-1 bg-gradient-to-r from-forest via-brand to-gold opacity-70" />
      <span
        aria-hidden
        className="pointer-events-none absolute -right-12 -bottom-14 size-40 rounded-full bg-mint/25 blur-2xl transition-opacity duration-500 group-hover:opacity-80"
      />
      <div className="relative flex items-start justify-between gap-3">
        <p className="text-[0.66rem] font-bold tracking-[0.16em] text-slate-600 uppercase">
          {[v.type, v.code].filter(Boolean).join(' · ')}
        </p>
        {badge}
      </div>
      <h2 id={id} className="relative mt-2 text-2xl leading-tight text-forest">
        {v.name}
      </h2>
      <p className="relative mt-2 flex items-center gap-1.5 text-sm text-slate-500">
        <span aria-hidden className="size-1.5 rounded-full bg-brand/60" />
        {v.hubName}
      </p>
      <p className="relative mt-5 flex flex-wrap gap-x-5 gap-y-2 text-sm font-semibold text-ink/70">
        <span className="inline-flex items-center gap-1.5">
          <BatteryCharging className="size-4 text-brand" aria-hidden />
          {v.batteryPercent === null ? 'Battery unknown' : `${Math.round(v.batteryPercent)}% battery`}
        </span>
        <span className="inline-flex items-center gap-1.5">
          <Gauge className="size-4 text-brand" aria-hidden />
          {v.rangeKm} km
        </span>
        <span className="inline-flex items-center gap-1.5">
          <Weight className="size-4 text-brand" aria-hidden />
          {v.payloadKg} kg
        </span>
      </p>
      {v.batteryPercent !== null && (
        <div
          role="meter"
          aria-label="Battery"
          aria-valuenow={v.batteryPercent}
          className="relative mt-4 h-2 overflow-hidden rounded-full bg-forest/10"
        >
          <div
            className="h-full rounded-full bg-gradient-to-r from-brand to-leaf transition-[width] duration-700"
            style={{ width: `${v.batteryPercent}%` }}
          />
        </div>
      )}
      <div className="relative">{children}</div>
    </article>
  )
}

/** "Reserve …" link to the vehicle's reservation page, for the bottom of a VehicleCard. */
export function ReserveLink({ vehicleId, children }: { vehicleId: number; children: ReactNode }) {
  return (
    <a
      href={`/vehicles/${vehicleId}/reserve`}
      className="mt-5 inline-flex items-center gap-1.5 rounded-lg text-sm font-bold text-brand transition-colors hover:text-forest"
    >
      {children}
      <ArrowRight className="size-4 transition-transform duration-300 group-hover:translate-x-1" aria-hidden />
    </a>
  )
}

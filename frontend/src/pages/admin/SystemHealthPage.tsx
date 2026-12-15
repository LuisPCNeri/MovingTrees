import { useCallback } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Banner } from '../../components/form'
import { CARD, KpiCard } from '../../components/KpiCard'
import { useLoad } from '../../components/useLoad'
import { dateTime, time } from '../../format'
import {
  alertPath,
  COMPONENT_LABELS as COMPONENTS,
  COMPONENT_UNITS as UNITS,
  getTechnicalMetrics,
  type HealthAlert,
} from '../../api/dashboard'

/** A measured value, or a dash when nothing was measured in the window. */
const measured = (value: number | null, unit: string) => (value === null ? '—' : `${value}${unit}`)

export function SystemHealthPage() {
  const { data, error } = useLoad(useCallback((signal: AbortSignal) => getTechnicalMetrics(signal), []))

  return (
    <AdminLayout active="System health" breadcrumb="Municipality / System health">
      <h1 className="text-3xl font-bold tracking-tight">System health</h1>
      {data && (
        <p className="mt-3 text-sm text-slate-600">
          How the service performed for your municipality from {time.format(new Date(data.windowStart))} to{' '}
          {time.format(new Date(data.windowEnd))}.
        </p>
      )}
      <div className="mt-6 max-w-6xl">
        {error && <Banner tone="error">{error.message}</Banner>}
        {!data && !error && <p className="text-sm text-slate-500">Loading…</p>}
        {data && (
          <>
            {data.degraded ? (
              <Banner tone="error">
                Service degraded: {data.activeAlerts.map((a) => COMPONENTS[a.component]).join(' and ')} above threshold.
              </Banner>
            ) : (
              <Banner tone="success">All services are healthy.</Banner>
            )}

            <section aria-label="Technical indicators" className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
              <KpiCard label="API requests" value={String(data.requestCount)} />
              <KpiCard label="Average latency" value={measured(data.averageLatencyMs, ' ms')} />
              <KpiCard label="P95 latency" value={measured(data.p95LatencyMs, ' ms')} />
              <KpiCard label="Error rate" value={measured(data.errorRatePercent, '%')}>
                <Threshold value={`${data.errorRateThresholdPercent}%`} />
              </KpiCard>
              <KpiCard label="Telemetry delay" value={measured(data.averageTelemetryDelaySeconds, ' s')}>
                <Threshold value={`${data.telemetryDelayThresholdSeconds} s`} />
              </KpiCard>
            </section>

            <section aria-label="Active alerts" className={`mt-6 ${CARD}`}>
              <h2 className="text-lg font-semibold">Active alerts</h2>
              {data.activeAlerts.length === 0 ? (
                <p className="mt-4 text-sm text-slate-500">No active alerts.</p>
              ) : (
                <ul className="mt-4 divide-y divide-slate-100 text-sm">
                  {data.activeAlerts.map((a) => (
                    <AlertRow key={a.id} alert={a} />
                  ))}
                </ul>
              )}
            </section>
          </>
        )}
      </div>
    </AdminLayout>
  )
}

function Threshold({ value }: { value: string }) {
  return <p className="mt-2 text-xs text-slate-500">Degraded at {value} or higher</p>
}

function AlertRow({ alert }: { alert: HealthAlert }) {
  const unit = UNITS[alert.component]
  return (
    <li className="flex flex-wrap items-baseline justify-between gap-2 py-3">
      <a href={alertPath(alert.id)} className="font-medium text-blue-700 hover:underline">
        {COMPONENTS[alert.component]}
      </a>
      <span className="text-slate-700">
        {alert.observedValue}
        {unit} observed · threshold {alert.thresholdValue}
        {unit}
      </span>
      <span className="text-slate-500">Since {dateTime(alert.raisedAt)}</span>
    </li>
  )
}

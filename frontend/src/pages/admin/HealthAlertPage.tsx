import { useCallback } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Breadcrumb, DetailList } from '../../components/Details'
import { Banner } from '../../components/form'
import { CARD } from '../../components/KpiCard'
import { CELL, Table } from '../../components/Table'
import { useLoad } from '../../components/useLoad'
import { dateTime } from '../../format'
import { COMPONENT_LABELS, COMPONENT_UNITS, getHealthAlert } from '../../api/dashboard'

export function HealthAlertPage({ id }: { id: string }) {
  const { data: alert, error } = useLoad(useCallback((signal: AbortSignal) => getHealthAlert(id, signal), [id]))
  // 404 = missing or from another municipality
  const notFound = error?.status === 404
  const unit = alert && COMPONENT_UNITS[alert.component]

  return (
    <AdminLayout active="System health" breadcrumb="Municipality / System health">
      <h1 className="text-3xl font-bold tracking-tight">{notFound ? 'Alert not found' : 'Health alert'}</h1>
      <Breadcrumb href="/admin/system-health" parent="System health" current={`Alert #${id}`} />

      {error && !notFound && <Banner tone="error">{error.message}</Banner>}
      {!alert && !error && <p className="mt-6 text-sm text-slate-500">Loading…</p>}
      {alert && (
        <div className="mt-6 grid max-w-6xl gap-4">
          <article aria-labelledby="component" className={CARD}>
            <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">
              {alert.status === 'DEGRADED' ? 'Degraded' : 'Recovered'}
            </p>
            <h2 id="component" className="mt-2 text-xl font-semibold">
              {COMPONENT_LABELS[alert.component]}
            </h2>
            <DetailList
              items={[
                ['Observed', `${alert.observedValue}${unit}`],
                ['Threshold', `${alert.thresholdValue}${unit}`],
                ['Raised', dateTime(alert.raisedAt)],
                ['Last checked', dateTime(alert.lastCheckedAt)],
                ['Recovered', alert.recoveredAt ? dateTime(alert.recoveredAt) : 'Not yet'],
              ]}
            />
          </article>

          <section aria-label="Recent errors" className={CARD}>
            <h2 className="text-lg font-semibold">Recent errors</h2>
            {alert.recentErrors.length === 0 ? (
              <p className="mt-4 text-sm text-slate-500">No recent server errors.</p>
            ) : (
              <div className="mt-4">
                <Table columns={['Time', 'Request', 'Status', 'Latency']}>
                  {alert.recentErrors.map((e, i) => (
                    <tr key={i}>
                      <td className={CELL}>{dateTime(e.occurredAt)}</td>
                      <td className={CELL}>
                        {e.httpMethod} {e.requestPath}
                      </td>
                      <td className={CELL}>{e.statusCode}</td>
                      <td className={CELL}>{e.latencyMs} ms</td>
                    </tr>
                  ))}
                </Table>
              </div>
            )}
          </section>
        </div>
      )}
    </AdminLayout>
  )
}

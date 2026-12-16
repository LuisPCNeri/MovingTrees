import { useCallback, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Field, Select } from '../../components/form'
import { CELL } from '../../components/Table'
import { TableCard } from '../../components/TableCard'
import { Tabs } from '../../components/Tabs'
import { dateTime } from '../../format'
import { ALERT_LABELS, listAlerts } from '../../api/alerts'
import { useHubs } from '../../api/hubs'

const TABS = { active: 'Active', resolved: 'Resolved' }

export function AlertsPage() {
  const hubs = useHubs()
  const [tab, setTab] = useState<keyof typeof TABS>('active')
  const [hubId, setHubId] = useState('')
  const [page, setPage] = useState(0)
  const active = tab === 'active'
  const load = useCallback((signal: AbortSignal) => listAlerts({ active, hubId, page }, signal), [active, hubId, page])

  // a new tab or hub starts again from the first page
  function show(change: () => void) {
    change()
    setPage(0)
  }

  return (
    <AdminLayout active="Hubs" breadcrumb="Municipality / Alerts">
      <h1 className="text-3xl font-bold tracking-tight">Occupancy alerts</h1>
      <p className="mt-3 text-sm text-slate-600">Hubs with too few or too many vehicles, and the alerts already resolved.</p>

      <div className="mt-6 sm:max-w-xs">
        <Field label="Hub" error={hubs.error}>
          <Select options={hubs.options} value={hubId} onChange={(e) => show(() => setHubId(e.target.value))}>
            <option value="">All hubs</option>
          </Select>
        </Field>
      </div>

      <Tabs label="Alerts" tabs={TABS} value={tab} onChange={(t) => show(() => setTab(t))} />
      <div role="tabpanel" id={`panel-${tab}`} aria-labelledby={`tab-${tab}`}>
        {/* a fresh card per tab, so the other tab's rows never show under these columns while loading */}
        <TableCard
          key={tab}
          title={active ? 'Active alerts' : 'Resolved alerts'}
          columns={active ? ['Hub', 'Problem', 'Raised'] : ['Hub', 'Problem', 'Raised', 'Resolved']}
          load={load}
          empty={active ? 'No active alerts. Every hub is within its range.' : 'No resolved alerts yet.'}
          onPage={setPage}
          row={(a) => (
            <tr key={a.id}>
              <td className={CELL}>
                <a href={`/hubs/${a.hub.id}`} className="font-semibold text-blue-700 hover:underline">
                  {a.hub.name}
                </a>
              </td>
              <td className={CELL}>{ALERT_LABELS[a.limitType]}</td>
              <td className={CELL}>{dateTime(a.raisedAt)}</td>
              {!active && <td className={CELL}>{a.clearedAt && dateTime(a.clearedAt)}</td>}
            </tr>
          )}
        />
      </div>
    </AdminLayout>
  )
}

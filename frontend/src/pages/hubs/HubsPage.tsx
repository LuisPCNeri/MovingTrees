import { useEffect, useState } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { CELL, Table } from '../../components/Table'
import { listHubs, type Hub } from '../../api/hubs'

const COLUMNS = ['Hub', 'Location', 'Green space', 'Vehicles']

/** Lists the hubs of the signed-in operator's municipality (GET /hubs). */

export function HubsPage() {
  const [hubs, setHubs] = useState<Hub[] | null>(null)
  const [error, setError] = useState<string | null>(null)

  // The abort stops a late response from updating the page after it unmounts.
  // A 403 never gets here: `request` already sends the user to /forbidden.
  useEffect(() => {
    const ctrl = new AbortController()
    listHubs(ctrl.signal)
      .then(setHubs)
      .catch((e: Error) => e.name !== 'AbortError' && setError(e.message))
    return () => ctrl.abort()
  }, [])

  return (
    <AdminLayout active="Hubs" breadcrumb="Municipality / Hubs">
      <h1 className="text-3xl font-bold tracking-tight">Connected hubs</h1>
      <p className="mt-3 text-sm text-slate-600">Distribute vehicles to meet each team's demand.</p>

      <section aria-labelledby="hubs" className="mt-7 rounded-xl border border-slate-200 bg-white shadow-sm">
        <div className="flex items-center justify-between px-5 py-5">
          <h2 id="hubs" className="text-lg font-semibold">
            Municipal hubs
          </h2>
          {hubs && <span className="text-xs text-slate-500">{hubs.length} records</span>}
        </div>

        {error ? (
          <p role="alert" className="px-5 pb-6 text-sm text-red-700">
            {error}
          </p>
        ) : !hubs ? (
          <p className="px-5 pb-6 text-sm text-slate-500">Loading…</p>
        ) : hubs.length === 0 ? (
          <p className="px-5 pb-6 text-sm text-slate-500">No hubs yet.</p>
        ) : (
          <Table columns={COLUMNS}>
            {hubs.map((h) => (
              <tr key={h.id}>
                <td className={CELL}>
                  {/* the hub detail page is its own ticket; the link is ready for it */}
                  <a href={`/hubs/${h.id}`} className="font-semibold text-blue-700 hover:underline">
                    {h.name}
                  </a>
                </td>
                {/* the API has no address, only coordinates; 4 decimals is about 11 m, enough to find the hub */}
                <td className={CELL}>
                  {h.latitude.toFixed(4)}, {h.longitude.toFixed(4)}
                </td>
                <td className={CELL}>{h.greenSpace ? 'Yes' : 'No'}</td>
                {/* occupancy = vehicles currently assigned to the hub */}
                <td className={CELL}>{h.occupancy}</td>
              </tr>
            ))}
          </Table>
        )}
      </section>
    </AdminLayout>
  )
}

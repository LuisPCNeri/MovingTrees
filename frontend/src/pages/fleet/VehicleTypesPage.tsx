import { useEffect, useState } from 'react'
import { Plus } from 'lucide-react'
import { AdminLayout } from '../../components/AdminLayout'
import { ConfirmBox } from '../../components/ConfirmBox'
import { Banner } from '../../components/form'
import { BUTTON_PRIMARY } from '../../components/styles'
import { CELL, Table } from '../../components/Table'
import { VehicleTypeDialog } from '../../components/VehicleTypeDialog'
import { deleteVehicleType, listVehicleTypes, type VehicleType } from '../../api/vehicleTypes'
import type { ApiError } from '../../api/users'

const COLUMNS = ['Name', 'Battery', 'Max load', 'Range', 'Actions']
const LINK = 'font-semibold hover:underline'

export function VehicleTypesPage() {
  const [types, setTypes] = useState<VehicleType[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  // 'new' opens the dialog empty, a type opens it to edit that type
  const [editing, setEditing] = useState<VehicleType | 'new' | null>(null)
  const [version, setVersion] = useState(0)
  const [deleting, setDeleting] = useState<VehicleType | null>(null)
  const [deleteError, setDeleteError] = useState<string | null>(null)

  useEffect(() => {
    const ctrl = new AbortController()
    listVehicleTypes(ctrl.signal)
      .then(setTypes)
      .catch((e: Error) => e.name !== 'AbortError' && setError(e.message))
    return () => ctrl.abort()
  }, [version])

  function saved() {
    setEditing(null)
    setVersion((v) => v + 1)
  }

  function askDelete(type: VehicleType) {
    setDeleting(type)
    setDeleteError(null)
  }

  async function remove(type: VehicleType) {
    setDeleting(null)
    try {
      await deleteVehicleType(type.id)
      setVersion((v) => v + 1)
    } catch (err) {
      const { status, message } = err as ApiError
      // the backend refuses with 409 while any vehicle still has this type
      setDeleteError(status === 409 ? `${type.name} is still used by vehicles, so it can't be deleted.` : message)
    }
  }

  return (
    <AdminLayout active="Vehicles" breadcrumb="Municipality / Vehicle types">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold tracking-tight">Vehicle types</h1>
          <p className="mt-3 text-sm text-slate-600">The kinds of vehicle in the municipal fleet and what each can carry.</p>
        </div>
        <button type="button" onClick={() => setEditing('new')} className={BUTTON_PRIMARY}>
          <Plus className="size-4" aria-hidden />
          New type
        </button>
      </div>

      <section aria-labelledby="types" className="mt-7 rounded-xl border border-slate-200 bg-white shadow-sm">
        <div className="flex items-center justify-between px-5 py-5">
          <h2 id="types" className="text-lg font-semibold">
            Catalogue
          </h2>
          {types && <span className="text-xs text-slate-500">{types.length} records</span>}
        </div>

        {(deleting || deleteError) && (
          <div className="px-5 pb-5">
            {deleting && (
              <ConfirmBox confirmLabel="Yes, delete" onConfirm={() => void remove(deleting)} onCancel={() => setDeleting(null)}>
                Delete {deleting.name} from the catalogue? This can't be undone.
              </ConfirmBox>
            )}
            {deleteError && <Banner tone="error">{deleteError}</Banner>}
          </div>
        )}

        {error ? (
          <p role="alert" className="px-5 pb-6 text-sm text-red-700">
            {error}
          </p>
        ) : !types ? (
          <p className="px-5 pb-6 text-sm text-slate-500">Loading…</p>
        ) : types.length === 0 ? (
          <p className="px-5 pb-6 text-sm text-slate-500">No vehicle types yet.</p>
        ) : (
          <Table columns={COLUMNS}>
            {types.map((t) => (
              <tr key={t.id}>
                <td className={`${CELL} font-medium text-slate-900`}>{t.name}</td>
                <td className={CELL}>{t.batteryCapacity} Wh</td>
                <td className={CELL}>{t.maxLoad} kg</td>
                <td className={CELL}>{t.autonomy} km</td>
                <td className={CELL}>
                  <button type="button" onClick={() => setEditing(t)} aria-label={`Edit ${t.name}`} className={`${LINK} text-blue-700`}>
                    Edit
                  </button>
                  <button
                    type="button"
                    onClick={() => askDelete(t)}
                    aria-label={`Delete ${t.name}`}
                    className={`ml-4 ${LINK} text-red-700`}
                  >
                    Delete
                  </button>
                </td>
              </tr>
            ))}
          </Table>
        )}
      </section>

      {editing && <VehicleTypeDialog type={editing === 'new' ? undefined : editing} onSaved={saved} onClose={() => setEditing(null)} />}
    </AdminLayout>
  )
}

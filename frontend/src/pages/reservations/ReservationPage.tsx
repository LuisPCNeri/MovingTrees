import { FieldWorkerLayout } from '../../components/AdminLayout'

const CARD = 'mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

// TODO: load the reservation with GET /reservations/{id} once the backend has it
export function ReservationPage({ id }: { id: string }) {
  return (
    <FieldWorkerLayout active="My reservations" breadcrumb="Field worker / My reservations">
      <h1 className="text-3xl font-bold tracking-tight">Reservation</h1>
      <nav aria-label="Breadcrumb" className="mt-3 text-sm text-slate-600">
        My reservations <span aria-hidden>/</span> <span aria-current="page">{id}</span>
      </nav>

      <p role="status" className={`${CARD} text-sm text-slate-600`}>
        Reservation details are not available yet.
      </p>
    </FieldWorkerLayout>
  )
}

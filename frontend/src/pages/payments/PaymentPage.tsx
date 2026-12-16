import { useCallback } from 'react'
import { FlaskConical } from 'lucide-react'
import { AdminLayout } from '../../components/AdminLayout'
import { Breadcrumb, DetailList } from '../../components/Details'
import { useLoad } from '../../components/useLoad'
import { getPayment, LEDGER_TYPES } from '../../api/paymentHistory'
import { dateTime, euros } from '../../format'

const CARD = 'mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'

export function PaymentPage({ id }: { id: string }) {
  const { data: p, error } = useLoad(useCallback((signal: AbortSignal) => getPayment(id, signal), [id]))
  // 400 = id is not a number, 404 = missing or from another municipality
  const notFound = error?.status === 404 || error?.status === 400

  return (
    <AdminLayout active="Payments" breadcrumb="Municipality / Payments">
      <h1 className="text-3xl font-bold tracking-tight">{notFound ? 'Movement not found' : 'Payment movement'}</h1>
      <Breadcrumb href="/admin/payments" parent="Payments" current={`#${id}`} />

      {p ? (
        <article aria-labelledby="movement" className={CARD}>
          <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">{LEDGER_TYPES[p.type]}</p>
          <h2 id="movement" className="mt-2 text-3xl font-semibold tabular-nums">
            {euros(Math.round(p.amount * 100))}
          </h2>
          {p.testTransaction && (
            <p className="mt-4 flex items-center gap-2 rounded-lg border border-amber-300 bg-amber-50 px-3 py-2 text-sm font-medium text-amber-900">
              <FlaskConical className="size-4 shrink-0" aria-hidden />
              Test transaction, no real monetary effect.
            </p>
          )}
          <DetailList
            items={[
              ['Date', dateTime(p.date)],
              ['Team', p.teamName],
              ['Worker', p.workerName],
              ['Vehicle', p.vehicleSerial],
            ]}
          />
        </article>
      ) : (
        <p role={error ? 'alert' : 'status'} className={`${CARD} text-sm text-slate-600`}>
          {notFound ? 'This movement does not exist or belongs to another municipality.' : (error?.message ?? 'Loading…')}
        </p>
      )}
    </AdminLayout>
  )
}

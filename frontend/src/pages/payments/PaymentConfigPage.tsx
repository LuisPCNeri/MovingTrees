import { useState, type FormEvent } from 'react'
import { AdminLayout } from '../../components/AdminLayout'
import { Breadcrumb } from '../../components/Details'
import { Banner, UnitField } from '../../components/form'
import { BUTTON_PRIMARY } from '../../components/styles'
import { useLoad } from '../../components/useLoad'
import { getPaymentConfig, updatePaymentConfig, type PaymentConfig } from '../../api/payments'
import type { ApiError } from '../../api/users'

const CARD = 'mt-6 max-w-2xl rounded-xl border border-slate-200 bg-white p-4 shadow-sm sm:p-6'
const FIELDS = { depositAmount: 'Deposit', overtimeRatePerMinute: 'Overtime rate per minute' } as const
type Errors = Partial<Record<keyof PaymentConfig, string>>

/** Amounts in euros: 0 or more, at most two decimals. */
const isAmount = (value: string) => /^\d+(\.\d{1,2})?$/.test(value.trim())

export function PaymentConfigPage() {
  const { data: config, setData, error: loadError } = useLoad(getPaymentConfig)
  const [errors, setErrors] = useState<Errors>({})
  const [error, setError] = useState<string | null>(null)
  const [saved, setSaved] = useState(false)
  const [saving, setSaving] = useState(false)

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const data = new FormData(e.currentTarget)
    const value = (name: keyof PaymentConfig) => String(data.get(name))
    const found: Errors = {}
    for (const name of Object.keys(FIELDS) as (keyof PaymentConfig)[])
      if (!isAmount(value(name))) found[name] = 'Enter an amount of 0 or more, with up to two decimals.'
    setErrors(found)
    setError(null)
    setSaved(false)
    if (Object.keys(found).length) return
    setSaving(true)
    try {
      setData(
        await updatePaymentConfig({
          depositAmount: Number(value('depositAmount')),
          overtimeRatePerMinute: Number(value('overtimeRatePerMinute')),
        }),
      )
      setSaved(true)
    } catch (err) {
      setErrors((err as ApiError).fieldErrors ?? {})
      setError((err as Error).message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <AdminLayout active="Payments" breadcrumb="Municipality / Payments">
      <h1 className="text-3xl font-bold tracking-tight">Deposit and overtime</h1>
      <Breadcrumb href="/admin/payments" parent="Payments" current="Settings" />
      <p className="mt-3 text-sm text-slate-600">Charged to the worker's team for each reservation in your municipality.</p>

      {config ? (
        <form onSubmit={(e) => void onSubmit(e)} noValidate aria-label="Payment settings" className={CARD}>
          <div className="grid items-start gap-x-4 gap-y-5 sm:grid-cols-2">
            <UnitField
              label={FIELDS.depositAmount}
              name="depositAmount"
              unit="€"
              defaultValue={config.depositAmount}
              error={errors.depositAmount}
            />
            <UnitField
              label={FIELDS.overtimeRatePerMinute}
              name="overtimeRatePerMinute"
              unit="€"
              defaultValue={config.overtimeRatePerMinute}
              error={errors.overtimeRatePerMinute}
            />
          </div>
          <p className="mt-3 text-xs text-slate-500">
            The deposit is held when a reservation is made and released when the trip ends. Overtime is charged for each whole minute beyond
            the maximum duration.
          </p>
          <button type="submit" disabled={saving} className={`mt-6 ${BUTTON_PRIMARY}`}>
            {saving ? 'Saving…' : 'Save'}
          </button>
          {error && <Banner tone="error">{error}</Banner>}
          {saved && <Banner tone="success">Saved. Reservations made from now on use these values.</Banner>}
        </form>
      ) : (
        <p role={loadError ? 'alert' : 'status'} className={`${CARD} text-sm text-slate-600`}>
          {loadError?.message ?? 'Loading…'}
        </p>
      )}
    </AdminLayout>
  )
}

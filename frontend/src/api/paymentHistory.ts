import { request, type Page } from './users'

// Mirrors the GET /payments items in docs/api.md
export interface LedgerEntry {
  id: number
  teamId: number
  teamName: string
  workerId: number
  workerName: string
  vehicleId: number
  vehicleSerial: string
  date: string
  type: 'DEPOSIT_HOLD' | 'DEPOSIT_RELEASE' | 'OVERTIME_CHARGE'
  /** EUR; releases are negative credits */
  amount: number
  testTransaction: boolean
}

export const LEDGER_TYPES: Record<LedgerEntry['type'], string> = {
  DEPOSIT_HOLD: 'Deposit held',
  DEPOSIT_RELEASE: 'Deposit released',
  OVERTIME_CHARGE: 'Overtime',
}

export interface PaymentQuery {
  teamId: string
  /** ISO instants; `from` inclusive, `to` exclusive */
  from: string
  to: string
  page: number
}

/** One page of the municipality's ledger movements, newest first, optionally for one team and period. */
export function listPayments(query: PaymentQuery, signal?: AbortSignal): Promise<Page<LedgerEntry>> {
  const params = new URLSearchParams({ page: String(query.page), size: '20' })
  for (const key of ['teamId', 'from', 'to'] as const) if (query[key]) params.set(key, query[key])
  return request(`/payments?${params}`, { signal })
}

/** GET /payments/{id}: 404 when the movement is missing or from another municipality. */
export function getPayment(id: string, signal?: AbortSignal): Promise<LedgerEntry> {
  return request(`/payments/${id}`, { signal })
}

import { json, request } from './users'

/** Municipal deposit and overtime rate, in EUR. */
export interface PaymentConfig {
  depositAmount: number
  overtimeRatePerMinute: number
}

export function getPaymentConfig(signal?: AbortSignal): Promise<PaymentConfig> {
  return request('/municipalities/me/payment-config', { signal })
}

/** Saves a new rules version; only reservations created afterwards use it. */
export function updatePaymentConfig(body: PaymentConfig): Promise<PaymentConfig> {
  return request('/municipalities/me/payment-config', json('PUT', body))
}

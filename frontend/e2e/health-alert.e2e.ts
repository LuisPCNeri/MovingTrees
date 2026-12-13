import { expect, test, type Page } from '@playwright/test'
import type { HealthAlertDetails, RecentApiError, TechnicalMetrics } from '../src/api/dashboard'
import type { Notification } from '../src/api/notifications'
import { HEALTHY } from '../src/test/health'
import { routePaged } from './paged'
import { cover } from './xray'

const ERROR_RATE_THRESHOLD = 5
const CHECKED_AT = '2026-12-13T10:05:00Z'

/**
 * The municipality's backend kept in memory: requests in the five-minute window, health alerts and the administrator's
 * notifications. `runMonitor` is one tick of the health scheduler.
 */
async function mockHealthBackend(page: Page) {
  const requests: RecentApiError[] = Array.from({ length: 38 }, (_, i) => ({
    occurredAt: `2026-12-13T10:0${i % 5}:00Z`,
    httpMethod: 'GET',
    requestPath: '/fleet/vehicles',
    statusCode: 200,
    latencyMs: 40,
  }))
  const alerts: HealthAlertDetails[] = []
  const notifications: Notification[] = []
  const serverErrors = () => requests.filter((r) => r.statusCode >= 500)
  const errorRate = () => Math.round((serverErrors().length / requests.length) * 10000) / 100

  await page.route('**/api/dashboard/technical', (route) => {
    const active = alerts.filter((a) => a.status === 'DEGRADED')
    const body: TechnicalMetrics = {
      ...HEALTHY,
      requestCount: requests.length,
      errorRatePercent: errorRate(),
      errorRateThresholdPercent: ERROR_RATE_THRESHOLD,
      degraded: active.length > 0,
      activeAlerts: active.map(({ id, component, thresholdValue, observedValue, raisedAt }) => ({
        id,
        component,
        thresholdValue,
        observedValue,
        raisedAt,
      })),
    }
    return route.fulfill({ json: body })
  })
  await page.route(/\/api\/dashboard\/alerts\/\d+$/, (route) => {
    const alert = alerts.find((a) => a.id === Number(route.request().url().split('/').at(-1)))
    return alert ? route.fulfill({ json: alert }) : route.fulfill({ status: 404, json: { message: 'Alert not found' } })
  })
  await routePaged(page, '**/api/notifications?*', notifications, (n, q) => q.get('unread') !== 'true' || !n.read)

  return {
    serverErrors: (...errors: Pick<RecentApiError, 'httpMethod' | 'requestPath' | 'statusCode'>[]) =>
      requests.push(...errors.map((e) => ({ ...e, occurredAt: '2026-12-13T10:04:00Z', latencyMs: 900 }))),
    runMonitor() {
      if (errorRate() < ERROR_RATE_THRESHOLD || alerts.some((a) => a.component === 'API' && a.status === 'DEGRADED')) return
      const id = alerts.length + 1
      alerts.push({
        id,
        component: 'API',
        status: 'DEGRADED',
        thresholdValue: ERROR_RATE_THRESHOLD,
        observedValue: errorRate(),
        raisedAt: CHECKED_AT,
        lastCheckedAt: CHECKED_AT,
        recoveredAt: null,
        recentErrors: serverErrors().slice(0, 20),
      })
      notifications.unshift({
        id: 100 + id,
        type: 'SERVICE_HEALTH_ALERT',
        reference: `/dashboard/alerts/${id}`,
        read: false,
        createdAt: CHECKED_AT,
      })
    },
  }
}

const bell = (page: Page) => page.getByRole('banner').getByRole('link', { name: /^Notifications/ })

test('a threshold crossing marks the service degraded, notifies the administrator and details the errors', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-51')
  const backend = await mockHealthBackend(page)
  await page.goto('/admin/system-health')
  await expect(page.getByText('All services are healthy.')).toBeVisible()
  await expect(bell(page)).toHaveAccessibleName('Notifications')

  // two 5xx out of 40 requests: a 5% error rate reaches the threshold
  backend.serverErrors(
    { httpMethod: 'GET', requestPath: '/hubs/overview', statusCode: 503 },
    { httpMethod: 'POST', requestPath: '/reservations', statusCode: 500 },
  )
  backend.runMonitor()
  await page.reload()

  await expect(page.getByText('Service degraded: API above threshold.')).toBeVisible()
  await expect(page.getByRole('region', { name: 'Technical indicators' })).toContainText('5%')
  await expect(bell(page)).toHaveAccessibleName('Notifications, 1 unread')

  await bell(page).click()
  await page.getByRole('link', { name: 'Service degraded: a health alert was raised' }).click()

  await expect(page).toHaveURL(/\/admin\/system-health\/alerts\/1$/)
  await expect(page.getByRole('heading', { name: 'API' })).toBeVisible()
  await expect(page.getByRole('article')).toContainText('Observed5%')
  const errors = page.getByRole('region', { name: 'Recent errors' }).locator('tbody tr')
  await expect(errors).toHaveCount(2)
  await expect(errors.nth(0)).toContainText('GET /hubs/overview')
  await expect(errors.nth(0)).toContainText('503')
  await expect(errors.nth(1)).toContainText('POST /reservations')
})

test('opens an active alert from the system health page', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-51')
  const backend = await mockHealthBackend(page)
  backend.serverErrors(
    { httpMethod: 'GET', requestPath: '/alerts', statusCode: 500 },
    { httpMethod: 'GET', requestPath: '/alerts', statusCode: 500 },
  )
  backend.runMonitor()
  await page.goto('/admin/system-health')

  await page.getByRole('region', { name: 'Active alerts' }).getByRole('link', { name: 'API' }).click()
  await expect(page.getByRole('heading', { name: 'API' })).toBeVisible()
  await page.getByRole('link', { name: 'System health' }).first().click()
  await expect(page).toHaveURL(/\/admin\/system-health$/)
})

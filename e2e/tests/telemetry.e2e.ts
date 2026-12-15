import { expect, test } from '@playwright/test'
import { HOME, injectFault, signedInPage, USERS } from '../support'

test('live telemetry updates, a fault notification and its automatic maintenance ticket are visible', async ({ browser }) => {
  const operator = await signedInPage(browser, USERS.operator, HOME.operator)
  const page = operator.page

  await page.goto('/fleet/live')
  await expect(page.getByRole('heading', { name: 'Live fleet' })).toBeVisible()
  await expect(page.getByRole('status')).toHaveText('Live', { timeout: 15_000 })

  const row = page.getByRole('row', { name: /E2E-BIKE-02/ })
  await expect(row).toBeVisible()
  const cells = row.getByRole('cell')
  await expect(cells.nth(2)).toHaveText('E2E Central Hub')
  await expect(cells.nth(3)).toHaveText(/^\d+%$/)
  const position = cells.nth(4)
  await expect(position).toHaveText(/^-?\d+\.\d{5}, -?\d+\.\d{5}$/)
  await expect(cells.nth(5)).toHaveText(/^(Locked|Unlocked)$/)
  await expect(cells.nth(6)).not.toHaveText('No reports yet')
  await expect(cells.nth(6)).not.toBeEmpty()

  const initialPosition = await position.textContent()
  await expect(position).not.toHaveText(initialPosition ?? '', { timeout: 20_000 })

  injectFault('E2E-BIKE-02', 'brake_failure', 'critical')

  await expect
    .poll(
      async () => {
        const response = await page.request.get('/api/notifications?page=0&size=20')
        if (!response.ok()) return false
        const body = (await response.json()) as {
          content?: Array<{ type: string; reference: string }>
        }
        return (
          body.content?.some(
            (notification) => notification.type === 'VEHICLE_FAULT' && notification.reference === 'E2E-BIKE-02',
          ) ?? false
        )
      },
      { timeout: 15_000 },
    )
    .toBe(true)

  const bell = page.getByRole('banner').getByRole('link', { name: /^Notifications/ })
  await bell.click()
  await expect(page.getByRole('heading', { name: 'Notifications', exact: true })).toBeVisible()
  await expect(page.getByRole('row', { name: /Fault reported on E2E-BIKE-02/ })).toBeVisible({ timeout: 15_000 })

  await page.goto('/maintenance')
  await expect(page.getByRole('heading', { name: 'Maintenance' })).toBeVisible()
  const ticketRow = page
    .getByRole('row', { name: /E2E-BIKE-02/ })
    .filter({ hasText: 'Brake failure' })
  await expect(ticketRow).toContainText('Automatic')
  await expect(ticketRow).toContainText('Critical')
  await expect(ticketRow).toContainText('Open')
  await ticketRow.getByRole('link', { name: /^#\d+$/ }).click()

  await expect(page.getByRole('heading', { level: 1, name: /^Ticket #\d+$/ })).toBeVisible()
  await expect(page.getByRole('article')).toContainText('Brake failure')
  await expect(page.getByRole('article')).toContainText('Automatic')
  await expect(page.getByRole('article')).toContainText('Critical')
  await expect(page.getByRole('region', { name: 'History' })).toContainText(
    /Telemetry fault: Brake failure \(critical\)/,
  )
  await operator.context.close()
})

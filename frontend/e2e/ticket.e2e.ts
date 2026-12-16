import { expect, test } from '@playwright/test'
import { mockTicketsApi } from './ticketsApi'
import { cover } from './xray'

// SC-18: André registers a high-severity brake problem, assigns it to Pedro and follows it to closure
test('tracks a high-severity brake ticket from opening to closure', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-46')
  await mockTicketsApi(page)
  await page.goto('/maintenance/new')
  await page.getByLabel(/^Vehicle/).selectOption({ label: 'MT-001 · Urban Cargo 500' })
  await page.getByLabel(/^Fault type/).selectOption({ label: 'Brake failure' })
  await page.getByLabel(/^Severity/).selectOption({ label: 'High' })
  await page.getByRole('button', { name: 'Open ticket' }).click()
  await expect(page.getByText('Ticket #1 opened for MT-001. Repair it by 13 Dec 2026 · 20:00.')).toBeVisible()

  await page.getByRole('link', { name: 'Back to the queue' }).click()
  await page.getByRole('link', { name: '#1' }).click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Ticket #1')
  await expect(page.getByRole('article')).toContainText('High · Open')

  await page.getByLabel('Technician').selectOption({ label: 'Pedro Santos' })
  await page.getByRole('button', { name: 'Assign' }).click()
  await expect(page.getByRole('article')).toContainText('Assigned toPedro Santos')
  for (const [action, status] of [
    ['Start work', 'In progress'],
    ['Mark as resolved', 'Resolved'],
    ['Close ticket', 'Closed'],
  ]) {
    await page.getByRole('button', { name: action }).click()
    await expect(page.getByRole('article')).toContainText(`High · ${status}`)
  }

  await expect(page.getByText('This ticket is closed.')).toBeVisible()
  await expect(page.getByRole('region', { name: 'History' }).getByRole('listitem')).toHaveText([
    'Ticket opened13 Dec 2026 · 12:00 · André Lopes',
    'Assigned to Pedro Santos13 Dec 2026 · 12:05 · André Lopes',
    'Open → In progress13 Dec 2026 · 12:10 · André Lopes',
    'In progress → Resolved13 Dec 2026 · 12:15 · André Lopes',
    'Resolved → Closed13 Dec 2026 · 12:20 · André Lopes',
  ])
})

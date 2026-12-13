import { expect, test, type Page } from '@playwright/test'
import { routePaged } from './paged'
import { cover } from './xray'

const note = (id: number, reference: string, read: boolean) => ({
  id,
  type: 'VEHICLE_FAULT',
  reference,
  read,
  createdAt: '2026-12-09T09:00:00Z',
})

// Mimics GET /notifications (optionally unread only, then pages) and PATCH /notifications/{id}/read over notes kept in memory
async function mockNotificationsApi(page: Page, notes: ReturnType<typeof note>[]) {
  await routePaged(page, '**/api/notifications?*', notes, (n, q) => q.get('unread') !== 'true' || !n.read)
  await page.route(/\/api\/notifications\/\d+\/read$/, (route) => {
    notes.find((n) => n.id === Number(route.request().url().split('/').at(-2)))!.read = true
    return route.fulfill({ status: 204 })
  })
}
const bell = (page: Page) => page.getByRole('banner').getByRole('link', { name: /^Notifications/ })

test('opens the notifications from the bell and marks one as read', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-45')
  await mockNotificationsApi(page, [note(7, 'MT-EB-01', false), note(6, 'MT-CB-02', false), note(5, 'MT-SC-03', true)])
  await page.route('**/api/alerts?*', (route) =>
    route.fulfill({ json: { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 } }),
  )
  await page.route('**/api/hubs', (route) => route.fulfill({ json: [] }))
  await page.goto('/alerts')
  await expect(bell(page)).toHaveAccessibleName('Notifications, 2 unread')

  await bell(page).click()
  await expect(page).toHaveURL(/\/notifications$/)
  const first = page.getByRole('row', { name: /MT-EB-01/ })
  await first.getByRole('button', { name: 'Mark as read' }).click()

  await expect(first).toContainText('Read')
  await expect(bell(page)).toHaveAccessibleName('Notifications, 1 unread')
  await expect(page.getByRole('row', { name: /MT-CB-02/ }).getByRole('button', { name: 'Mark as read' })).toBeVisible()
})

test('shows an empty list and a bell without a badge', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-45')
  await mockNotificationsApi(page, [])
  await page.goto('/notifications')

  await expect(page.getByText('No notifications yet.')).toBeVisible()
  await expect(bell(page)).toHaveAccessibleName('Notifications')
})

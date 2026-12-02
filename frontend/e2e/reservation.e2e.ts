import { expect, test } from '@playwright/test'

test('opens a reservation in the field worker area without calling the API yet', async ({ page }) => {
  const apiCalls: string[] = []
  page.on('request', (r) => new URL(r.url()).pathname.startsWith('/api/') && apiCalls.push(r.url()))

  await page.goto('/reservations/42')
  await expect(page.getByRole('heading', { name: 'Reservation', exact: true })).toBeVisible()
  await expect(page.locator('[aria-current="page"]', { hasText: 'My reservations' })).toBeVisible()
  await expect(page.getByRole('status')).toHaveText('Reservation details are not available yet.')
  expect(apiCalls).toEqual([])
})

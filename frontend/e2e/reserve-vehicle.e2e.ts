import { expect, test } from '@playwright/test'

test('opens the reserve page and switches to a scheduled reservation without calling the API yet', async ({ page }) => {
  const apiCalls: string[] = []
  page.on('request', (r) => new URL(r.url()).pathname.startsWith('/api/') && apiCalls.push(r.url()))

  await page.goto('/vehicles/7/reserve')
  await expect(page.getByRole('heading', { name: 'Reserve a vehicle' })).toBeVisible()
  await expect(page.getByLabel('Expected return')).toBeVisible()

  await page.getByRole('button', { name: 'Scheduled' }).click()
  await expect(page.getByLabel('Start time')).toBeVisible()
  expect(apiCalls).toEqual([])
})

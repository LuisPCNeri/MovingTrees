import { expect, test } from '@playwright/test'
import { cover } from './xray'

test('validates the task requirements without calling the API yet', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-36')
  const apiCalls: string[] = []
  page.on('request', (r) => new URL(r.url()).pathname.startsWith('/api/') && apiCalls.push(r.url()))

  await page.goto('/recommend')
  await page.getByRole('button', { name: 'Find the best vehicle' }).click()
  await expect(page.getByText('Enter the load in kg, more than 0.')).toBeVisible()

  await page.getByLabel(/^Estimated load/).fill('40')
  await page.getByLabel(/^Total distance/).fill('18')
  await page.getByRole('button', { name: 'Find the best vehicle' }).click()
  await expect(page.getByRole('status')).toHaveText('Recommendations are not available yet.')
  expect(apiCalls).toEqual([])
})

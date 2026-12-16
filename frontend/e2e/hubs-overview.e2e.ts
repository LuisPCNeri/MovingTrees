import { expect, test } from '@playwright/test'

// One hub per state: below its range with an alert, within it, and above it with an alert
const OVERVIEW = [
  { id: 1, name: 'Jardim Botânico', occupancy: 1, minOccupancy: 3, maxOccupancy: 10, activeAlert: { id: 5, limitType: 'MINIMUM' } },
  { id: 2, name: 'Parque Central', occupancy: 6, minOccupancy: 3, maxOccupancy: 10, activeAlert: null },
  { id: 3, name: 'Praça do Peixe', occupancy: 9, minOccupancy: null, maxOccupancy: 8, activeAlert: { id: 6, limitType: 'MAXIMUM' } },
].map((h) => ({
  ...h,
  municipality: 'Aveiro',
  activeAlert: h.activeAlert && { ...h.activeAlert, raisedAt: '2026-12-04T09:30:00Z' },
}))

test('shows each hub against its range with its alert', async ({ page }) => {
  await page.route('**/api/hubs/overview', (route) => route.fulfill({ json: OVERVIEW }))
  await page.goto('/hubs/overview')

  await expect(page.getByText('2 hubs need attention.')).toBeVisible()
  const cards = page.getByRole('list', { name: 'Hubs' }).getByRole('listitem')
  await expect(cards).toHaveCount(3)

  await expect(cards.nth(0)).toContainText('1vehicles')
  await expect(cards.nth(0)).toContainText('Range: 3–10 vehicles')
  await expect(cards.nth(0)).toContainText('Below range')
  await expect(cards.nth(0)).toContainText(/Too few vehicles since 4 Dec 2026/)

  await expect(cards.nth(1)).toContainText('Within range')
  await expect(cards.nth(1)).not.toContainText('since')

  await expect(cards.nth(2)).toContainText('Range: Up to 8 vehicles')
  await expect(cards.nth(2)).toContainText('Above range')
  await expect(cards.nth(2)).toContainText(/Too many vehicles since/)
})

test('opens a hub from its card', async ({ page }) => {
  await page.route('**/api/hubs/overview', (route) => route.fulfill({ json: OVERVIEW }))
  await page.goto('/hubs/overview')
  await expect(page.getByRole('link', { name: 'Praça do Peixe' })).toHaveAttribute('href', '/hubs/3')
})

test('says when the municipality has no hubs to watch', async ({ page }) => {
  await page.route('**/api/hubs/overview', (route) => route.fulfill({ json: [] }))
  await page.goto('/hubs/overview')
  await expect(page.getByText('No hubs yet.')).toBeVisible()
  await expect(page.getByText(/need attention/)).toBeHidden()
})

test('sends a user who is not a fleet operator away from the overview', async ({ page }) => {
  await page.route('**/api/hubs/overview', (route) => route.fulfill({ status: 403, json: { message: 'Forbidden', fieldErrors: {} } }))
  await page.goto('/hubs/overview')
  await expect(page).toHaveURL(/\/forbidden$/)
})

import { expect, test, type Page } from '@playwright/test'
import { HUBS } from './fleet'

const CREATED = {
  id: 3,
  name: 'Praça do Peixe',
  latitude: 40.6436,
  longitude: -8.6546,
  greenSpace: false,
  municipality: 'Aveiro',
  occupancy: 0,
}

// GET /hubs lists HUBS; POST /hubs answers `created` and records the body it got
async function mockHubsApi(page: Page, created: [number, unknown] = [201, CREATED]) {
  const posted: unknown[] = []
  await page.route('**/api/hubs', (route) => {
    if (route.request().method() !== 'POST') return route.fulfill({ json: HUBS })
    posted.push(route.request().postDataJSON())
    return route.fulfill({ status: created[0], json: created[1] })
  })
  return posted
}

async function fill(page: Page) {
  await page.getByLabel(/^Name/).fill('Praça do Peixe')
  await page.getByLabel(/^Latitude/).fill('40.6436')
  await page.getByLabel(/^Longitude/).fill('-8.6546')
}

test('registers a hub from the list and goes back to it', async ({ page }) => {
  const posted = await mockHubsApi(page)
  await page.goto('/hubs')
  await page.getByRole('link', { name: 'New hub' }).click()
  await expect(page.getByRole('heading', { name: 'Register hub' })).toBeVisible()

  await fill(page)
  await page.getByLabel(/green space/).check()
  await page.getByRole('button', { name: 'Save hub' }).click()

  await expect(page).toHaveURL(/\/hubs$/)
  expect(posted).toEqual([{ name: 'Praça do Peixe', latitude: 40.6436, longitude: -8.6546, greenSpace: true }])
})

test('lists the missing and invalid fields and sends nothing', async ({ page }) => {
  const posted = await mockHubsApi(page)
  await page.goto('/hubs/new')
  await page.getByLabel(/^Latitude/).fill('95')

  await page.getByRole('button', { name: 'Save hub' }).click()

  const summary = page.getByRole('alert')
  await expect(summary.getByRole('heading', { name: 'Hub not saved' })).toBeVisible()
  await expect(summary.getByRole('listitem')).toHaveText([
    'Enter the hub name.',
    'Enter a latitude between -90 and 90.',
    'Enter a longitude between -180 and 180.',
  ])
  await summary.getByRole('button', { name: 'Correct values' }).click()
  await expect(page.getByLabel(/^Name/)).toBeFocused()
  expect(posted).toEqual([])
})

test('stays on the form when the name is taken', async ({ page }) => {
  await mockHubsApi(page, [
    409,
    { message: 'Hub name already exists in the municipality: Praça do Peixe', fieldErrors: { name: 'must be unique' } },
  ])
  await page.goto('/hubs/new')
  await fill(page)
  await page.getByRole('button', { name: 'Save hub' }).click()

  await expect(page.getByRole('alert').getByText('A hub with this name already exists.')).toBeVisible()
  await expect(page).toHaveURL(/\/hubs\/new$/)
})

test('cancel goes back to the hubs list', async ({ page }) => {
  await mockHubsApi(page)
  await page.goto('/hubs/new')
  await page.getByRole('link', { name: 'Cancel' }).click()
  await expect(page).toHaveURL(/\/hubs$/)
})

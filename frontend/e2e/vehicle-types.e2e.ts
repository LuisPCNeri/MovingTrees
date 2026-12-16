import { expect, test, type Page } from '@playwright/test'
import { TYPES } from './fleet'
import { cover } from './xray'

const IN_USE = 1

// Mimics the /vehicle-types API: keeps the catalogue in memory, refuses to delete a type a vehicle still uses,
// and records every write it gets.
async function mockTypesApi(page: Page) {
  let types = [...TYPES]
  const writes: { method: string; url: string; body: unknown }[] = []
  await page.route('**/api/vehicle-types**', (route) => {
    const req = route.request()
    const id = Number(req.url().split('/').pop())
    if (req.method() === 'GET') return route.fulfill({ json: types })
    writes.push({ method: req.method(), url: new URL(req.url()).pathname, body: req.postDataJSON() })
    if (req.method() === 'DELETE') {
      if (id === IN_USE)
        return route.fulfill({ status: 409, json: { message: 'Vehicle type is in use and cannot be deleted', fieldErrors: {} } })
      types = types.filter((t) => t.id !== id)
      return route.fulfill({ status: 204 })
    }
    const saved = { id: req.method() === 'POST' ? 3 : id, ...req.postDataJSON(), municipalityId: 1 }
    types = req.method() === 'POST' ? [...types, saved] : types.map((t) => (t.id === id ? saved : t))
    return route.fulfill({ status: req.method() === 'POST' ? 201 : 200, json: saved })
  })
  return writes
}

const rows = (page: Page) => page.getByRole('table').locator('tbody tr')

test('creates a vehicle type and shows it in the catalogue', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-31')
  const writes = await mockTypesApi(page)
  await page.goto('/fleet/vehicle-types')
  await page.getByRole('button', { name: 'New type' }).click()

  const dialog = page.getByRole('dialog', { name: 'New vehicle type' })
  await dialog.getByLabel(/^Name/).fill('Electric Tricycle')
  await dialog.getByLabel(/^Battery capacity/).fill('750')
  await dialog.getByLabel(/^Maximum load/).fill('120')
  await dialog.getByLabel(/^Range/).fill('35')
  await dialog.getByRole('button', { name: 'Create type' }).click()

  await expect(dialog).toBeHidden()
  await expect(rows(page).last()).toHaveText('Electric Tricycle750 Wh120 kg35 kmEditDelete')
  await expect(page.getByText('3 records')).toBeVisible()
  expect(writes).toEqual([
    { method: 'POST', url: '/api/vehicle-types', body: { name: 'Electric Tricycle', batteryCapacity: 750, maxLoad: 120, autonomy: 35 } },
  ])
})

test('keeps the dialog open while a field is invalid', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-31')
  const writes = await mockTypesApi(page)
  await page.goto('/fleet/vehicle-types')
  await page.getByRole('button', { name: 'New type' }).click()

  const dialog = page.getByRole('dialog')
  await dialog.getByLabel(/^Battery capacity/).fill('0')
  await dialog.getByRole('button', { name: 'Create type' }).click()

  await expect(dialog.getByText('Enter the type name.')).toBeVisible()
  await expect(dialog.getByText('Enter the battery capacity in Wh, as a whole number above 0.')).toBeVisible()
  await expect(dialog.getByLabel(/^Name/)).toHaveAttribute('aria-invalid', 'true')
  expect(writes).toEqual([])
})

test('edits a vehicle type from its row', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-31')
  const writes = await mockTypesApi(page)
  await page.goto('/fleet/vehicle-types')
  await page.getByRole('button', { name: 'Edit City Scooter Pro' }).click()

  const dialog = page.getByRole('dialog', { name: 'Edit City Scooter Pro' })
  await expect(dialog.getByLabel(/^Maximum load/)).toHaveValue('25')
  await dialog.getByLabel(/^Maximum load/).fill('30')
  await dialog.getByRole('button', { name: 'Save changes' }).click()

  await expect(dialog).toBeHidden()
  await expect(rows(page).last()).toHaveText('City Scooter Pro300 Wh30 kg40 kmEditDelete')
  expect(writes).toEqual([
    { method: 'PUT', url: '/api/vehicle-types/2', body: { name: 'City Scooter Pro', batteryCapacity: 300, maxLoad: 30, autonomy: 40 } },
  ])
})

test('refuses to delete a type that vehicles still use', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-31')
  await mockTypesApi(page)
  await page.goto('/fleet/vehicle-types')
  await page.getByRole('button', { name: 'Delete Urban Cargo 500' }).click()
  await page.getByRole('alertdialog').getByRole('button', { name: 'Yes, delete' }).click()

  await expect(page.getByRole('alert')).toHaveText("Urban Cargo 500 is still used by vehicles, so it can't be deleted.")
  await expect(rows(page)).toHaveCount(2)
})

test('deletes an unused type after confirming', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-31')
  const writes = await mockTypesApi(page)
  await page.goto('/fleet/vehicle-types')
  await page.getByRole('button', { name: 'Delete City Scooter Pro' }).click()
  await page.getByRole('alertdialog').getByRole('button', { name: 'Yes, delete' }).click()

  await expect(rows(page)).toHaveCount(1)
  await expect(page.getByText('City Scooter Pro')).toBeHidden()
  expect(writes).toEqual([{ method: 'DELETE', url: '/api/vehicle-types/2', body: null }])
})

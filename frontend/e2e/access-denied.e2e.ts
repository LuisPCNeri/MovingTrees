import { expect, test, type Page } from '@playwright/test'
import { routeHubs, TYPES } from './fleet'
import { cover } from './xray'

const PAULO = { id: 7, name: 'Paulo Reis', username: 'paulo@cm-aveiro.pt', role: 'FIELD_WORKER', status: 'ACTIVE' }
const GENERIC = 'Wrong email or password, or the account is not active.'

// Like the backend: only Paulo's password signs in; a wrong password and an inactive account both get 401.
// Operator endpoints answer 403 to a field worker.
async function mockBackend(page: Page) {
  await page.route('**/api/auth/login', (route) => {
    const { username, password } = route.request().postDataJSON()
    return username === PAULO.username && password === 'password123'
      ? route.fulfill({ json: PAULO })
      : route.fulfill({ status: 401, json: { message: 'Invalid credentials', fieldErrors: {} } })
  })
  await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: TYPES }))
  await routeHubs(page)
  await page.route(/\/api\/hubs\/\d+\/vehicles/, (route) => route.fulfill({ json: [] }))
  await page.route('**/api/tickets?*', (route) =>
    route.fulfill({ status: 403, json: { message: 'Only active fleet operators can manage maintenance tickets' } }),
  )
}

async function signIn(page: Page, username: string, password: string) {
  await page.goto('/')
  await page.getByLabel('Work email').fill(username)
  await page.getByLabel('Password', { exact: true }).fill(password)
  await page.getByRole('button', { name: 'Sign in' }).click()
}

// SC-02: Paulo only gets field-worker features; the operator maintenance queue is refused with no operator data
test('a field worker sees only field-worker features and is refused the maintenance queue', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-30')
  await mockBackend(page)
  await signIn(page, PAULO.username, 'password123')

  await expect(page).toHaveURL(/\/vehicles$/)
  const sections = page.getByRole('navigation', { name: 'Sections' })
  await expect(page.getByRole('complementary')).toContainText('Field worker')
  // field-worker sections are offered; operator and administrator sections are not, whatever else the nav gains later
  for (const section of ['Vehicles', 'My reservations']) await expect(sections.getByRole('link', { name: section })).toBeVisible()
  for (const section of ['Overview', 'Hubs', 'Maintenance', 'Users', 'Rules and rates', 'Payments'])
    await expect(sections.getByText(section, { exact: true })).toHaveCount(0)

  await page.goto('/maintenance')

  await expect(page).toHaveURL(/\/forbidden$/)
  await expect(page.getByRole('heading', { name: 'Access restricted' })).toBeVisible()
  await expect(page.getByRole('table')).toHaveCount(0)
  await expect(page.getByRole('heading', { name: 'Maintenance' })).toHaveCount(0)
  await expect(page.getByText(/fleet operators/)).toHaveCount(0)
})

// SC-02 alternative: a wrong password and an inactive account get the same message, so neither is revealed
for (const [label, username, password] of [
  ['invalid credentials', PAULO.username, 'wrong-password'],
  ['an inactive account', 'rita@cm-aveiro.pt', 'password123'],
]) {
  test(`${label} show the generic sign-in message`, async ({ page }, testInfo) => {
    cover(testInfo, 'MT-30')
    await mockBackend(page)
    await signIn(page, username, password)

    await expect(page.getByRole('alert')).toHaveText(GENERIC)
    await expect(page).toHaveURL(/\/$/)
  })
}

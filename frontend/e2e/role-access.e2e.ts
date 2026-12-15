import { devices, expect, test, type Page } from '@playwright/test'
import { profile } from '../src/test/session'
import type { Role } from '../src/api/users'
import { mockFleetApi, routeHubs, TYPES } from './fleet'
import { mockReservationsApi } from './reservationsApi'
import { cover } from './xray'

const sections = (page: Page) => page.getByRole('navigation', { name: 'Sections' })
const emptyPage = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }

/** Signs in like a seeded account: the login reply sends the app home, which then reads the session from GET /auth/me. */
async function signIn(page: Page, role: Role) {
  await page.route('**/api/auth/login', (route) => route.fulfill({ json: profile(role) }))
  await page.route('**/api/auth/me', (route) => route.fulfill({ json: profile(role) }))
  await page.goto('/')
  await page.getByLabel('Work email').fill('paulo@cm-aveiro.pt')
  await page.getByLabel('Password', { exact: true }).fill('password123')
  await page.getByRole('button', { name: 'Sign in' }).click()
}

/** Collects the paths of API requests from now on. */
function apiRequests(page: Page) {
  const paths: string[] = []
  page.on('request', (r) => {
    const { pathname } = new URL(r.url())
    if (pathname.startsWith('/api/')) paths.push(pathname)
  })
  return paths
}

test('an administrator only sees municipal sections and is refused a fleet page', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-30')
  await page.route('**/api/teams', (route) => route.fulfill({ json: [] }))
  await page.route('**/api/users?*', (route) => route.fulfill({ json: emptyPage }))
  await signIn(page, 'MUNICIPAL_ADMINISTRATOR')

  await expect(page).toHaveURL(/\/admin\/users$/)
  await expect(sections(page).getByRole('link')).toHaveText(['Users', 'Rules and rates', 'Payments', 'Analytics', 'System health'])

  const requests = apiRequests(page)
  await page.goto('/fleet/dashboard')
  await expect(page).toHaveURL(/\/forbidden$/)
  await expect(page.getByRole('heading', { name: 'Access restricted' })).toBeVisible()
  expect(requests.filter((p) => p.startsWith('/api/fleet'))).toEqual([])
})

test('a fleet operator only sees fleet sections and is refused the users page', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-30')
  await mockFleetApi(page)
  await signIn(page, 'FLEET_OPERATOR')

  await expect(page).toHaveURL(/\/fleet\/dashboard$/)
  await expect(sections(page).getByRole('link')).toHaveText(['Overview', 'Vehicles', 'Hubs', 'Maintenance'])

  const requests = apiRequests(page)
  await page.goto('/admin/users')
  await expect(page).toHaveURL(/\/forbidden$/)
  expect(requests.filter((p) => p.startsWith('/api/users'))).toEqual([])
})

test('a visitor without a session is sent to sign in', async ({ page }) => {
  await page.route('**/api/auth/me', (route) => route.fulfill({ status: 401, json: { message: 'Not signed in' } }))
  await page.goto('/reservations')
  await expect(page).toHaveURL(/\/$/)
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible()
})

test.describe('on a phone', () => {
  const { viewport, userAgent, deviceScaleFactor, isMobile, hasTouch } = devices['Pixel 7']
  test.use({ viewport, userAgent, deviceScaleFactor, isMobile, hasTouch })

  test('a field worker moves between sections from the drawer without reloading', async ({ page }) => {
    await mockReservationsApi(page, [], [])
    await routeHubs(page)
    await page.route('**/api/vehicle-types', (route) => route.fulfill({ json: TYPES }))
    await signIn(page, 'FIELD_WORKER')
    await expect(page).toHaveURL(/\/vehicles$/)
    await page.goto('/reservations')
    await expect(page.getByRole('heading', { name: 'My reservations' })).toBeVisible()
    await page.evaluate(() => Object.assign(window, { sameDocument: true }))

    await expect(sections(page)).toBeHidden()
    await page.getByRole('button', { name: 'Open menu' }).click()
    await sections(page).getByRole('link', { name: 'Recommendations' }).click()

    await expect(page).toHaveURL(/\/recommend$/)
    await expect(page.getByRole('heading', { name: 'Vehicle recommendations' })).toBeVisible()
    await expect(sections(page)).toBeHidden()
    expect(await page.evaluate(() => 'sameDocument' in window)).toBe(true)
  })
})

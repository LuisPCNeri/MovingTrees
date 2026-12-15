import { expect, test, type Page } from '@playwright/test'
import { cover } from './xray'

const FLEET_OPERATOR = { id: 5, name: 'Paulo Silva', username: 'paulo@cm-aveiro.pt', role: 'FLEET_OPERATOR', status: 'ACTIVE' }

// POST /auth/login accepts only paulo@cm-aveiro.pt / password123, like a seeded account
async function mockLogin(page: Page) {
  await page.route('**/api/auth/login', (route) => {
    const { username, password } = route.request().postDataJSON()
    return username === FLEET_OPERATOR.username && password === 'password123'
      ? route.fulfill({ json: FLEET_OPERATOR })
      : route.fulfill({ status: 401, json: { message: 'Invalid credentials', fieldErrors: {} } })
  })
}

async function signIn(page: Page, password: string) {
  await page.getByLabel('Work email').fill(FLEET_OPERATOR.username)
  await page.getByLabel('Password', { exact: true }).fill(password)
  await page.getByRole('button', { name: 'Sign in' }).click()
}

test('signs in and opens the start page of the role', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-30')
  await mockLogin(page)
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible()

  await signIn(page, 'password123')

  await expect(page).toHaveURL(/\/fleet\/dashboard$/)
})

test('refuses wrong credentials and stays on the sign-in page', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-30')
  await mockLogin(page)
  await page.goto('/')

  await signIn(page, 'wrong-password')

  await expect(page.getByRole('alert')).toHaveText('Wrong email or password, or the account is not active.')
  await expect(page).toHaveURL(/\/$/)
})

test('signs out from the restricted page to sign in with another account', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-30')
  let signedOut = false
  await page.route('**/api/auth/logout', (route) => {
    signedOut = true
    return route.fulfill({ status: 204 })
  })
  await page.goto('/forbidden')
  await page.getByRole('button', { name: 'Sign in with another account' }).click()
  await expect.poll(() => signedOut).toBe(true)
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible()
})

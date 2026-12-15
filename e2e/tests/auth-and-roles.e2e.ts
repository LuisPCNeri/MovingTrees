import { expect, test } from '@playwright/test'
import { fillLogin, HOME, PASSWORD, signIn, signedInPage, uniqueToken, USERS } from '../support'

test('refuses wrong credentials and stays on the sign-in page', async ({ page }) => {
  await page.goto('/')
  await fillLogin(page, USERS.operator, 'wrong-password')
  await page.getByRole('button', { name: 'Sign in' }).click()

  await expect(page.getByRole('alert')).toHaveText('Wrong email or password, or the account is not active.')
  await expect(page).toHaveURL(/\/$/)
})

test('sends each role to its home page and signs out', async ({ browser }) => {
  for (const [role, email, heading] of [
    ['admin', USERS.admin, 'People who move the city'],
    ['operator', USERS.operator, 'The city in motion'],
    ['worker', USERS.worker, 'Vehicles'],
    ['tech', USERS.tech, 'My repairs'],
  ] as const) {
    const { page, context } = await signedInPage(browser, email, HOME[role])
    await expect(page.getByRole('heading', { name: heading, exact: true })).toBeVisible()
    await page.getByRole('button', { name: 'Sign out' }).click()
    await expect(page.getByRole('heading', { name: 'Sign in', exact: true })).toBeVisible()
    await context.close()
  }
})

test('shows the restricted page for a route outside the role and returns to sign in', async ({ browser }) => {
  const { page, context } = await signedInPage(browser, USERS.operator, HOME.operator)

  await page.goto('/admin/users')
  await expect(page).toHaveURL(/\/forbidden$/)
  await expect(page.getByRole('heading', { name: 'Access restricted' })).toBeVisible()
  await expect(page.getByText("Your account can't open this page, or your session has ended.")).toBeVisible()

  await page.getByRole('button', { name: 'Sign in with another account' }).click()
  await expect(page.getByRole('heading', { name: 'Sign in', exact: true })).toBeVisible()
  await context.close()
})

test('an administrator creates inactive access, activates it and the user can sign in', async ({ browser }) => {
  const token = uniqueToken()
  const name = `E2E Agent ${token}`
  const email = `e2e-agent-${token}@example.test`
  const admin = await signedInPage(browser, USERS.admin, HOME.admin)
  const page = admin.page

  await page.getByRole('link', { name: 'Create user' }).click()
  await expect(page.getByRole('heading', { name: 'Create access' })).toBeVisible()
  await page.getByLabel(/Full name/).fill(name)
  await page.getByLabel(/Work email/).fill(email)
  await page.getByLabel(/^Role/).selectOption('FIELD_WORKER')
  await page.getByLabel(/^Team/).selectOption({ label: 'E2E Municipal Team' })
  await page.getByLabel(/Temporary password/).fill(PASSWORD)
  await page.getByRole('button', { name: 'Create access' }).click()

  await expect(page).toHaveURL(/\/admin\/users$/)
  const row = page.getByRole('row', { name: new RegExp(email) })
  await expect(row).toContainText('Inactive')
  await page.getByRole('link', { name: `Edit ${name}` }).click()
  await expect(page).toHaveURL(/\/admin\/users\/\d+$/)
  await expect(page.getByRole('heading', { name, exact: true })).toBeVisible()
  await expect(page.getByRole('region', { name: 'Access' })).toContainText('Inactive')
  await expect(page.getByText('This user cannot sign in until their access is activated.')).toBeVisible()

  const denied = await browser.newContext()
  const deniedPage = await denied.newPage()
  await deniedPage.goto('/')
  await fillLogin(deniedPage, email)
  await deniedPage.getByRole('button', { name: 'Sign in' }).click()
  await expect(deniedPage.getByRole('alert')).toHaveText('Wrong email or password, or the account is not active.')
  await denied.close()

  await page.getByRole('button', { name: 'Activate access' }).click()
  await expect(page.getByRole('status')).toHaveText(`Access activated. ${name} can now sign in.`)
  await expect(page.getByRole('region', { name: 'Access' })).toContainText('Active')
  await expect(page.getByText('This user can sign in.')).toBeVisible()
  await admin.context.close()

  const allowed = await browser.newContext()
  const allowedPage = await allowed.newPage()
  await signIn(allowedPage, email, HOME.worker)
  await expect(allowedPage.getByRole('heading', { name: 'Vehicles', exact: true })).toBeVisible()
  await allowed.close()
})

import { expect, type Browser, type BrowserContext, type Page } from '@playwright/test'
import { execFileSync } from 'node:child_process'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

export const PASSWORD = 'e2e-password'

export const USERS = {
  admin: 'e2e-admin@example.test',
  operator: 'e2e-operator@example.test',
  worker: 'e2e-worker@example.test',
  tech: 'e2e-tech@example.test',
} as const

export const HOME = {
  admin: '/admin/users',
  operator: '/fleet/dashboard',
  worker: '/vehicles',
  tech: '/tech/tickets',
} as const

export const PNG_1X1 = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==',
  'base64',
)

const ROOT_DIR = process.env.E2E_ROOT_DIR ?? path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const COMPOSE_PROJECT = process.env.E2E_COMPOSE_PROJECT ?? 'movingtrees-e2e'

export const uniqueToken = () => `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`

export const localDateTimeInput = (date: Date) =>
  new Date(date.getTime() - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 16)

export async function fillLogin(page: Page, email: string, password = PASSWORD) {
  await page.getByLabel('Work email').fill(email)
  await page.getByLabel('Password', { exact: true }).fill(password)
}

export async function signIn(page: Page, email: string, expectedPath: string, password = PASSWORD) {
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Sign in', exact: true })).toBeVisible()
  await fillLogin(page, email, password)
  await page.getByRole('button', { name: 'Sign in' }).click()
  const escaped = expectedPath.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  await expect(page).toHaveURL(new RegExp(`${escaped}$`))
}

export async function signedInPage(
  browser: Browser,
  email: string,
  expectedPath: string,
): Promise<{ page: Page; context: BrowserContext }> {
  const context = await browser.newContext()
  const page = await context.newPage()
  await signIn(page, email, expectedPath)
  return { page, context }
}

export async function signOut(page: Page) {
  await page.getByRole('button', { name: 'Sign out' }).click()
  await expect(page.getByRole('heading', { name: 'Sign in', exact: true })).toBeVisible()
}

export function injectFault(serial: string, faultType: string, severity: string) {
  try {
    execFileSync(
      'docker',
      [
        'compose',
        '-p',
        COMPOSE_PROJECT,
        '-f',
        path.join(ROOT_DIR, 'compose.yaml'),
        'exec',
        '-T',
        'simulator',
        'python',
        '-m',
        'simulator',
        '--inject-fault',
        serial,
        faultType,
        severity,
      ],
      { cwd: ROOT_DIR, encoding: 'utf8', stdio: 'pipe' },
    )
  } catch (error) {
    const failure = error as { message: string; stdout?: string; stderr?: string }
    throw new Error(`Fault injection failed: ${failure.stderr || failure.stdout || failure.message}`)
  }
}

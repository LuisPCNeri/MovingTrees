// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../test/mockApi'
import { LoginPage } from './LoginPage'

const profile = (role: string) => ({ id: 5, name: 'Paulo Silva', username: 'paulo@cm-aveiro.pt', role, status: 'ACTIVE' })

async function signIn(email = ' paulo@cm-aveiro.pt ', password = 'secret pass') {
  await userEvent.type(screen.getByLabelText('Work email'), email)
  await userEvent.type(screen.getByLabelText('Password', { selector: 'input' }), password)
  await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('LoginPage', () => {
  it('sends the credentials to the sign-in endpoint', async () => {
    vi.stubGlobal('location', { assign: vi.fn() })
    const fetch = mockApi(() => [200, profile('FIELD_WORKER')])
    render(<LoginPage />)

    await signIn()

    const [url, init] = fetch.mock.calls[0]
    expect(url).toBe('/api/auth/login')
    expect(init?.method).toBe('POST')
    expect(JSON.parse(String(init?.body))).toEqual({ username: 'paulo@cm-aveiro.pt', password: 'secret pass' })
  })

  it.each([
    ['MUNICIPAL_ADMINISTRATOR', '/admin/users'],
    ['FLEET_OPERATOR', '/fleet/dashboard'],
    ['FIELD_WORKER', '/vehicles'],
    ['FIELD_TECHNICIAN', '/tech/tickets'],
  ])('takes a %s to their start page', async (role, home) => {
    const assign = vi.fn()
    vi.stubGlobal('location', { assign })
    mockApi(() => [200, profile(role)])
    render(<LoginPage />)

    await signIn()

    expect(assign).toHaveBeenCalledWith(home)
  })

  it('stays put for a role that has no pages yet', async () => {
    const assign = vi.fn()
    vi.stubGlobal('location', { assign })
    mockApi(() => [200, profile('CLIENT_MANAGER')])
    render(<LoginPage />)

    await signIn()

    expect((await screen.findByRole('status')).textContent).toBe('Signed in as Paulo Silva. There are no pages for your role here yet.')
    expect(assign).not.toHaveBeenCalled()
  })

  it('says the credentials were not accepted, without saying which part', async () => {
    mockApi(() => [401, { message: 'Invalid credentials', fieldErrors: {} }])
    render(<LoginPage />)

    await signIn()

    expect((await screen.findByRole('alert')).textContent).toBe('Wrong email or password, or the account is not active.')
    expect(screen.getByRole('button', { name: 'Sign in' })).toHaveProperty('disabled', false)
  })

  it('clears the error once the credentials change', async () => {
    mockApi(() => [401, { message: 'Invalid credentials', fieldErrors: {} }])
    render(<LoginPage />)
    await signIn()
    await screen.findByRole('alert')

    await userEvent.type(screen.getByLabelText('Password', { selector: 'input' }), 'x')

    expect(screen.queryByRole('alert')).toBeNull()
  })

  it('shows other errors from the server', async () => {
    mockApi(() => [500, { message: 'Server error', fieldErrors: {} }])
    render(<LoginPage />)
    await signIn()
    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
  })

  it('signs in with Enter from the password field', async () => {
    const assign = vi.fn()
    vi.stubGlobal('location', { assign })
    const fetch = mockApi(() => [200, profile('FLEET_OPERATOR')])
    render(<LoginPage />)

    await userEvent.type(screen.getByLabelText('Work email'), 'paulo@cm-aveiro.pt')
    await userEvent.type(screen.getByLabelText('Password', { selector: 'input' }), 'secret pass{Enter}')

    expect(fetch.mock.calls.map(([url]) => url)).toEqual(['/api/auth/login'])
    await vi.waitFor(() => expect(assign).toHaveBeenCalledWith('/fleet/dashboard'))
  })

  it('shows it is signing in while waiting', async () => {
    mockApi(() => new Promise<Response>(() => {}))
    render(<LoginPage />)
    await signIn()
    expect(screen.getByRole('button', { name: 'Signing in…' })).toHaveProperty('disabled', true)
  })
})

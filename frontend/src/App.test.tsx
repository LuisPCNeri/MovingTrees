// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import App from './App'
import { pageOf, mockFleet } from './test/fleet'
import { apiCalls, mockApi } from './test/mockApi'
import { profile } from './test/session'

const goTo = (path: string) => history.replaceState({}, '', path)
const sections = () => within(screen.getByRole('navigation', { name: 'Sections' }))

beforeEach(() => goTo('/'))

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('App', () => {
  it('opens a page for its role, with only that role in the sidebar', async () => {
    goTo('/fleet/vehicles')
    mockFleet((url) => (url === '/api/auth/me' ? [200, profile('FLEET_OPERATOR')] : [200, pageOf([])]))

    render(<App />)

    expect(await screen.findByRole('heading', { name: 'Vehicles' })).toBeTruthy()
    expect(
      sections()
        .getAllByRole('link')
        .map((a) => a.textContent),
    ).toEqual(['Overview', 'Vehicles', 'Hubs', 'Maintenance'])
    expect(screen.getByText('Paulo Reis')).toBeTruthy()
    expect(screen.getByText('Fleet operator')).toBeTruthy()
  })

  it('sends another role to /forbidden without asking for the page data', async () => {
    goTo('/fleet/vehicles')
    const fetch = mockApi((url) =>
      url === '/api/auth/me' ? [200, profile('MUNICIPAL_ADMINISTRATOR')] : [500, { message: 'not expected' }],
    )

    render(<App />)

    await waitFor(() => expect(location.pathname).toBe('/forbidden'))
    expect(await screen.findByRole('heading', { name: 'Access restricted' })).toBeTruthy()
    expect(apiCalls(fetch).map(([url]) => url)).toEqual(['/api/auth/me'])
  })

  it('sends a visitor without a session to sign in', async () => {
    goTo('/admin/users')
    const fetch = mockApi((url) => (url === '/api/auth/me' ? [401, { message: 'Not signed in' }] : [500, { message: 'not expected' }]))

    render(<App />)

    await waitFor(() => expect(location.pathname).toBe('/'))
    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeTruthy()
    expect(apiCalls(fetch).map(([url]) => url)).toEqual(['/api/auth/me'])
  })

  it('leaves the page to the backend when the session cannot be read', async () => {
    goTo('/fleet/vehicles')
    mockFleet((url) => (url === '/api/auth/me' ? [503, { message: 'Down' }] : [200, pageOf([])]))

    render(<App />)

    expect(await screen.findByRole('heading', { name: 'Vehicles' })).toBeTruthy()
    expect(location.pathname).toBe('/fleet/vehicles')
  })

  // jsdom cannot follow links itself, so a changed path and screen mean App took the click over
  it('follows in-app links without reloading the page', async () => {
    goTo('/fleet/vehicles')
    mockFleet((url) => (url === '/api/auth/me' ? [200, profile('FLEET_OPERATOR')] : [200, pageOf([])]), { hubs: [200, []] })

    render(<App />)
    await screen.findByRole('heading', { name: 'Vehicles' })
    await userEvent.click(sections().getByRole('link', { name: 'Hubs' }))

    expect(location.pathname).toBe('/hubs')
    expect(await screen.findByRole('heading', { name: 'Connected hubs' })).toBeTruthy()
  })

  it('sends the user to sign in again when the session expires while using a page', async () => {
    goTo('/fleet/vehicles')
    mockFleet((url) => (url === '/api/auth/me' ? [200, profile('FLEET_OPERATOR')] : [401, { message: 'Not signed in' }]))

    render(<App />)

    await waitFor(() => expect(location.pathname + location.search).toBe('/?expired'))
    expect(await screen.findByText('Your session has ended. Sign in again to continue.')).toBeTruthy()
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeTruthy()
  })
})

// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AdminLayout, FieldWorkerLayout, TechnicianLayout } from './AdminLayout'
import { SessionContext } from './session'
import { mockApi } from '../test/mockApi'
import { profile } from '../test/session'
import type { Role } from '../api/users'

const signedIn = (role: Role, active = 'Users') =>
  render(
    <SessionContext.Provider value={profile(role)}>
      <AdminLayout active={active} breadcrumb="Municipality / Users" children={null} />
    </SessionContext.Provider>,
  )

const sections = () => within(screen.getByRole('navigation', { name: 'Sections' }))
const links = () =>
  Object.fromEntries(
    sections()
      .getAllByRole('link')
      .map((a) => [a.textContent, a.getAttribute('href')]),
  )

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('AdminLayout', () => {
  it('before the session is known, shows the sections of the role the page is for', () => {
    history.replaceState({}, '', '/hubs')
    render(<AdminLayout active="Hubs" breadcrumb="Municipality / Hubs" children={null} />)

    expect(links()).toEqual({ Overview: '/fleet/dashboard', Vehicles: '/fleet/vehicles', Hubs: '/hubs', Maintenance: '/maintenance' })
    expect(sections().getByRole('link', { name: 'Hubs' }).getAttribute('aria-current')).toBe('page')
  })

  it('before the session is known, a field worker page shows the field worker sections', () => {
    history.replaceState({}, '', '/reservations/4')
    render(<FieldWorkerLayout active="My reservations" breadcrumb="Field worker / My reservations" children={null} />)

    expect(links()).toEqual({
      Vehicles: '/vehicles',
      Recommendations: '/recommend',
      'My reservations': '/reservations',
      'Active trip': '/trips/active',
      'Trip history': '/trips',
      'Report a problem': '/report-problem',
    })
  })

  it('before the session is known, a technician page shows the technician sections', () => {
    history.replaceState({}, '', '/tech/tickets')
    render(<TechnicianLayout active="My repairs" breadcrumb="Technician / My repairs" children={null} />)

    expect(links()).toEqual({ 'My repairs': '/tech/tickets' })
  })

  it('shows no sections rather than guessing on a page every role can open', () => {
    history.replaceState({}, '', '/notifications')
    render(<AdminLayout active="" breadcrumb="Notifications" children={null} />)

    expect(sections().queryAllByRole('link')).toEqual([])
  })

  it('shows only the signed-in role sections, with its name and role', () => {
    history.replaceState({}, '', '/notifications')
    signedIn('MUNICIPAL_ADMINISTRATOR')

    expect(links()).toEqual({
      Users: '/admin/users',
      'Rules and rates': '/admin/rules',
      Payments: '/admin/payments',
      Analytics: '/admin/dashboard',
      'System health': '/admin/system-health',
    })
    expect(screen.getByText('Paulo Reis')).toBeTruthy()
    expect(screen.getByText('Municipal administrator')).toBeTruthy()
  })

  it('opens the menu as a drawer and gives focus back when Escape closes it', async () => {
    const user = userEvent.setup()
    signedIn('FIELD_WORKER', 'Vehicles')
    const open = screen.getByRole('button', { name: 'Open menu' })

    await user.click(open)
    expect(open.getAttribute('aria-expanded')).toBe('true')
    expect(document.activeElement).toBe(
      within(screen.getByRole('complementary', { name: 'Main menu' })).getByRole('button', { name: 'Close menu' }),
    )

    await user.keyboard('{Escape}')
    expect(open.getAttribute('aria-expanded')).toBe('false')
    expect(document.activeElement).toBe(open)
  })

  it('jumps to a page from the search palette', async () => {
    const user = userEvent.setup()
    signedIn('FLEET_OPERATOR', 'Overview')

    await user.keyboard('{Control>}k{/Control}')
    const dialog = screen.getByRole('dialog', { name: 'Search pages' })
    await user.keyboard('occupancy')
    expect(
      within(dialog)
        .getAllByRole('button')
        .map((b) => b.textContent),
    ).toEqual(['Hub occupancy/hubs/overview', 'Occupancy alerts/alerts'])

    await user.keyboard('{Enter}')
    expect(location.pathname).toBe('/hubs/overview')
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it.each([
    ['MUNICIPAL_ADMINISTRATOR', ['Users', 'Rules and rates', 'Payments', 'Analytics', 'System health']],
    ['FLEET_OPERATOR', ['Overview', 'Vehicles', 'Hubs', 'Maintenance']],
    ['FIELD_WORKER', ['Vehicles', 'Recommendations', 'My reservations', 'Active trip', 'Trip history', 'Report a problem']],
    ['FIELD_TECHNICIAN', ['My repairs']],
  ] as [Role, string[]][])('gives a signed-in %s only its own sections', (role, items) => {
    history.replaceState({}, '', '/notifications')
    signedIn(role, '')

    expect(Object.keys(links())).toEqual(items)
  })

  it.each([
    ['ends the session', [204, null]],
    ['treats an already ended session as signed out', [401, { message: 'Not signed in' }]],
  ] as [string, [number, unknown]][])('signs out: %s, then goes to sign in', async (_, reply) => {
    history.replaceState({}, '', '/admin/users')
    const fetch = mockApi(() => (reply[0] === 204 ? Promise.resolve(new Response(null, { status: 204 })) : reply))
    signedIn('MUNICIPAL_ADMINISTRATOR')

    await userEvent.click(screen.getByRole('button', { name: 'Sign out' }))

    await waitFor(() => expect(location.pathname).toBe('/'))
    expect(fetch).toHaveBeenCalledWith('/api/auth/logout', { method: 'POST' })
  })

  it('stays signed in and says so when signing out fails', async () => {
    history.replaceState({}, '', '/admin/users')
    mockApi(() => [503, { message: 'Service unavailable' }])
    signedIn('MUNICIPAL_ADMINISTRATOR')

    await userEvent.click(screen.getByRole('button', { name: 'Sign out' }))

    expect((await screen.findByRole('alert')).textContent).toBe('Could not sign out: Service unavailable')
    expect(location.pathname).toBe('/admin/users')
  })
})

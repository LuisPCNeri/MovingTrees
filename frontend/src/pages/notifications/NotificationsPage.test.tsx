// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import { NotificationsPage } from './NotificationsPage'

const note = (id: number, reference: string, read: boolean, type = 'VEHICLE_FAULT') => ({
  id,
  type,
  reference,
  read,
  createdAt: '2026-12-09T09:00:00Z',
})
const page = (content: unknown[]) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: 1 })

/** Keeps the notifications in memory: GET lists them, PATCH marks one read; the bell counts the unread ones. */
function open(
  notes = [note(7, 'MT-EB-01', false), note(6, 'MT-CB-02', false), note(5, 'MT-SC-03', true)],
  patch: [number, unknown] = [204, null],
) {
  const fetch = mockApi(
    (url, init) => {
      if (init?.method === 'PATCH') {
        if (patch[0] === 204) notes.find((n) => url === `/api/notifications/${n.id}/read`)!.read = true
        return patch[0] === 204 ? Promise.resolve(new Response(null, { status: 204 })) : patch
      }
      return [200, page(notes)]
    },
    () => notes.filter((n) => !n.read).length,
  )
  render(<NotificationsPage />)
  return fetch
}
const rows = async () => (await screen.findAllByRole('row')).slice(1)
const bell = () => screen.getByRole('link', { name: /^Notifications/ })

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('NotificationsPage', () => {
  it('lists the notifications newest first with their read state', async () => {
    open()

    expect((await rows()).map((r) => [...r.querySelectorAll('td')].map((c) => c.textContent))).toEqual([
      ['Fault reported on MT-EB-01', '9 Dec 2026 · 09:00', 'Mark as read'],
      ['Fault reported on MT-CB-02', '9 Dec 2026 · 09:00', 'Mark as read'],
      ['Fault reported on MT-SC-03', '9 Dec 2026 · 09:00', 'Read'],
    ])
  })

  it('shows the unread count on the header bell', async () => {
    open()

    await vi.waitFor(() => expect(bell().getAttribute('aria-label')).toBe('Notifications, 2 unread'))
    expect(bell().textContent).toBe('2')
  })

  it('marks a notification as read and lowers the badge', async () => {
    const fetch = open()
    await vi.waitFor(() => expect(bell().textContent).toBe('2'))

    await userEvent.click(within((await rows())[0]).getByRole('button', { name: 'Mark as read' }))

    expect(fetch).toHaveBeenCalledWith('/api/notifications/7/read', { method: 'PATCH' })
    await vi.waitFor(async () => expect((await rows())[0].textContent).toContain('Read'))
    expect(within((await rows())[0]).queryByRole('button')).toBeNull()
    await vi.waitFor(() => expect(bell().textContent).toBe('1'))
  })

  it('reports a notification that could not be marked as read', async () => {
    open(undefined, [404, { message: 'Notification not found: 7' }])

    await userEvent.click(within((await rows())[0]).getByRole('button', { name: 'Mark as read' }))

    expect((await screen.findByRole('alert')).textContent).toBe('Could not mark it as read: Notification not found: 7')
  })

  it('names unknown types by their type and reference', async () => {
    open([note(1, 'TICKET-4', false, 'TICKET_CREATED')])

    expect((await rows())[0].textContent).toContain('Ticket created: TICKET-4')
  })

  it('links a service health notification to its alert details', async () => {
    open([note(2, '/dashboard/alerts/9', false, 'SERVICE_HEALTH_ALERT')])

    const link = within((await rows())[0]).getByRole('link', { name: 'Service degraded: a health alert was raised' })
    expect(link.getAttribute('href')).toBe('/admin/system-health/alerts/9')
  })

  it('says so when there are no notifications, with no badge', async () => {
    open([])

    expect(await screen.findByText('No notifications yet.')).toBeTruthy()
    expect(bell().getAttribute('aria-label')).toBe('Notifications')
    expect(bell().textContent).toBe('')
  })
})

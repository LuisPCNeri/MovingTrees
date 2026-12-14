// @vitest-environment jsdom
import { afterEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import { AdminLayout, FieldWorkerLayout, TechnicianLayout } from './AdminLayout'

const sections = () => within(screen.getByRole('navigation', { name: 'Sections' }))
const links = () =>
  Object.fromEntries(
    sections()
      .getAllByRole('link')
      .map((a) => [a.textContent, a.getAttribute('href')]),
  )

afterEach(cleanup)

describe('AdminLayout', () => {
  it('links the fleet sections that have a page and marks the current one', () => {
    render(<AdminLayout active="Hubs" breadcrumb="Municipality / Hubs" children={null} />)

    expect(links()).toEqual({
      Overview: '/fleet/dashboard',
      Vehicles: '/fleet/vehicles',
      Hubs: '/hubs',
      Users: '/admin/users',
      Maintenance: '/maintenance',
      Payments: '/admin/payments',
      Analytics: '/admin/dashboard',
      'System health': '/admin/system-health',
    })
    expect(sections().getByRole('link', { name: 'Hubs' }).getAttribute('aria-current')).toBe('page')
    expect(sections().getByRole('link', { name: 'Analytics' }).getAttribute('href')).toBe('/admin/dashboard')
  })

  it('links every field worker section', () => {
    render(<FieldWorkerLayout active="Vehicles" breadcrumb="Field worker / Vehicles" children={null} />)

    expect(links()).toEqual({
      Vehicles: '/vehicles',
      Recommendations: '/recommend',
      'My reservations': '/reservations',
      'Active trip': '/trips/active',
      'Trip history': '/trips',
      'Report a problem': '/report-problem',
    })
  })

  it('links the technician sections', () => {
    render(<TechnicianLayout active="My repairs" breadcrumb="Technician / My repairs" children={null} />)

    expect(links()).toEqual({ 'My repairs': '/tech/tickets' })
  })

  it('links the technician sections', () => {
    render(<TechnicianLayout active="My repairs" breadcrumb="Technician / My repairs" children={null} />)

    expect(links()).toEqual({ 'My repairs': '/tech/tickets' })
  })
})

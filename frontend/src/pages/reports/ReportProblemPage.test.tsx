// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { apiCalls, mockApi } from '../../test/mockApi'
import { ReportProblemPage } from './ReportProblemPage'

const HUBS = [{ id: 1, name: 'Parque Central', latitude: 0, longitude: 0, greenSpace: true, occupancy: 3 }]
const BIKE = {
  id: 7,
  uniqueSerial: 'MT-CB-01',
  batteryPercent: 80,
  hub: { id: 1, name: 'Parque Central' },
  type: { id: 3, name: 'Cargo Bike', batteryCapacity: 500, maxLoad: 80, autonomy: 50 },
}
const photo = (bytes: number, type = 'image/jpeg') => new File([new Uint8Array(bytes)], 'brake.jpg', { type })

/** GET /hubs and the hub's vehicles answer the selectors, POST /tickets/reports answers `send`. */
function open(send: [number, unknown] = [201, { id: 31, vehicleSerial: 'MT-CB-01' }]) {
  const fetch = mockApi((url, init) => {
    if (url === '/api/hubs') return [200, HUBS]
    if (init?.method === 'POST') return send
    return [200, [BIKE]]
  })
  render(<ReportProblemPage />)
  return fetch
}
const posts = (fetch: ReturnType<typeof mockApi>) => apiCalls(fetch).filter(([, init]) => init?.method === 'POST')
const send = () => userEvent.click(screen.getByRole('button', { name: 'Send report' }))
const chooseBike = async () => {
  await screen.findByRole('option', { name: 'MT-CB-01 · Cargo Bike' })
  await userEvent.selectOptions(screen.getByLabelText('Vehicle'), 'MT-CB-01 · Cargo Bike')
}

beforeEach(() => {
  vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: () => 'blob:preview', revokeObjectURL: vi.fn() }))
})
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('ReportProblemPage', () => {
  it('requires a description and points at that field', async () => {
    const fetch = open()
    await chooseBike()

    await send()

    expect(screen.getByText('Describe the problem.')).toBeTruthy()
    expect(document.activeElement).toBe(screen.getByLabelText(/^Description/))
    expect(posts(fetch)).toHaveLength(0)
  })

  it('requires a vehicle', async () => {
    const fetch = open()
    await screen.findByRole('option', { name: 'MT-CB-01 · Cargo Bike' })
    await userEvent.type(screen.getByLabelText(/^Description/), 'front brake loses pressure')

    await send()

    expect(screen.getByText('Choose the vehicle or enter its ID.')).toBeTruthy()
    expect(posts(fetch)).toHaveLength(0)
  })

  it('previews the chosen photo', async () => {
    open()

    await userEvent.upload(screen.getByLabelText(/^Photo/), photo(1000))

    expect(screen.getByRole('img', { name: 'Photo preview' }).getAttribute('src')).toBe('blob:preview')
  })

  it.each([
    [photo(5 * 1024 * 1024 + 1), 'The photo must be 5 MB or smaller.'],
    [photo(1000, 'image/gif'), 'Use a JPEG, PNG or WebP photo.'],
  ])('refuses a photo it cannot send', async (file, message) => {
    const fetch = open()
    await chooseBike()
    await userEvent.type(screen.getByLabelText(/^Description/), 'front brake loses pressure')

    await userEvent.upload(screen.getByLabelText(/^Photo/), file, { applyAccept: false })
    await send()

    expect(screen.getByText(message)).toBeTruthy()
    expect(screen.queryByRole('img', { name: 'Photo preview' })).toBeNull()
    expect(posts(fetch)).toHaveLength(0)
  })

  it('sends the report with its photo as multipart data', async () => {
    const fetch = open()
    await chooseBike()
    await userEvent.type(screen.getByLabelText(/^Description/), 'front brake loses pressure')
    const picture = photo(1000)
    await userEvent.upload(screen.getByLabelText(/^Photo/), picture)

    await send()

    expect((await screen.findByRole('status')).textContent).toBe('Report sent. Ticket #31 was opened for MT-CB-01.')
    const body = posts(fetch)[0][1]?.body as FormData
    expect([body.get('vehicleId'), body.get('description'), body.get('photo')]).toEqual(['7', 'front brake loses pressure', picture])
  })

  it('uses a typed vehicle ID', async () => {
    const fetch = open()
    await userEvent.type(screen.getByLabelText(/^Or enter the vehicle ID/), '12')
    await userEvent.type(screen.getByLabelText(/^Description/), 'flat tyre')

    await send()

    await screen.findByRole('status')
    expect((posts(fetch)[0][1]?.body as FormData).get('vehicleId')).toBe('12')
  })

  it('shows the backend field errors next to the field', async () => {
    open([400, { message: 'Validation failed', fieldErrors: { description: 'must not be blank' } }])
    await chooseBike()
    await userEvent.type(screen.getByLabelText(/^Description/), '   x')

    await send()

    expect(await screen.findByText('must not be blank')).toBeTruthy()
  })
})

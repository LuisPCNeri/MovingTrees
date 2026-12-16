// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { mockApi } from '../../test/mockApi'
import type { Recommendations } from '../../api/recommendations'
import { RecommendPage } from './RecommendPage'

const HUBS = [
  { id: 1, name: 'Parque Central', latitude: 0, longitude: 0, greenSpace: true, occupancy: 3 },
  { id: 2, name: 'Jardim Botânico', latitude: 0, longitude: 0, greenSpace: false, occupancy: 1 },
]
const bike = (id: number, uniqueSerial: string, batteryPercent: number) => ({
  id,
  uniqueSerial,
  type: 'Cargo Bike',
  batteryPercent,
  maxLoadKg: 80,
  autonomyKm: 42,
})
const ranked: Recommendations = { vehicles: [bike(24, 'MT-024', 86), bike(27, 'MT-027', 68)], unmet: [], message: null }
const none = (unmet: Recommendations['unmet'], message: string): Recommendations => ({ vehicles: [], unmet, message })

// GET /hubs answers HUBS; POST /recommendations answers `reply`
const mockRecommend = (reply: [number, unknown] = [200, ranked]) => mockApi((url) => (url === '/api/hubs' ? [200, HUBS] : reply))
const posts = (fetch: ReturnType<typeof mockApi>) => fetch.mock.calls.filter(([url]) => url === '/api/recommendations')

const input = (label: RegExp) => screen.getByLabelText(label) as HTMLInputElement
const find = () => userEvent.click(screen.getByRole('button', { name: 'Find the best vehicle' }))
async function search(load = '40', distance = '18') {
  await screen.findByRole('option', { name: 'Parque Central' })
  await userEvent.type(input(/^Estimated load/), load)
  await userEvent.type(input(/^Total distance/), distance)
  await find()
}

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('RecommendPage', () => {
  it('opens in the field worker area with Recommendations selected', () => {
    mockRecommend()
    render(<RecommendPage />)
    expect(screen.getByText('Recommendations', { selector: '[aria-current="page"]' })).toBeTruthy()
  })

  it('asks for the load and the distance before searching', async () => {
    const fetch = mockRecommend()
    render(<RecommendPage />)
    await screen.findByRole('option', { name: 'Parque Central' })
    await find()

    expect(screen.getByText('Enter the load in whole kg, more than 0.')).toBeTruthy()
    expect(screen.getByText('Enter the total distance in whole km, more than 0.')).toBeTruthy()
    expect(input(/^Estimated load/).getAttribute('aria-invalid')).toBe('true')
    expect(posts(fetch)).toEqual([])
  })

  it('rejects a load of zero or with decimals', { meta: { requirements: ['MT-36'] } }, async () => {
    mockRecommend()
    render(<RecommendPage />)
    await search('0', '18')
    expect(screen.getByText('Enter the load in whole kg, more than 0.')).toBeTruthy()
    expect(screen.queryByText(/total distance in whole km/)).toBeNull()

    await userEvent.clear(input(/^Estimated load/))
    await userEvent.type(input(/^Estimated load/), '2.5')
    await find()
    expect(screen.getByText('Enter the load in whole kg, more than 0.')).toBeTruthy()
  })

  it('asks for a hub when the municipality has none', async () => {
    mockApi((url) => (url === '/api/hubs' ? [200, []] : [200, ranked]))
    render(<RecommendPage />)
    await userEvent.type(input(/^Estimated load/), '40')
    await userEvent.type(input(/^Total distance/), '18')
    await find()
    expect(screen.getByText('Choose the hub to collect from.')).toBeTruthy()
  })

  it('sends the hub and requirements and lists the vehicles in ranked order', { meta: { requirements: ['MT-36'] } }, async () => {
    const fetch = mockRecommend()
    render(<RecommendPage />)
    await screen.findByRole('option', { name: 'Jardim Botânico' })
    await userEvent.selectOptions(screen.getByLabelText('Collection hub'), 'Jardim Botânico')
    await search('40', '18')

    expect(JSON.parse(String(posts(fetch)[0][1]?.body))).toEqual({ hubId: 2, loadKg: 40, distanceKm: 18 })
    expect(await screen.findByRole('heading', { name: '2 options for your task' })).toBeTruthy()
    const [first, second] = screen.getAllByRole('listitem').filter((li) => li.closest('ol'))
    expect(first.textContent).toContain('MT-024')
    expect(first.textContent).toContain('1st choice')
    expect(first.textContent).toContain('Jardim Botânico')
    expect(first.textContent).toContain('86% battery42 km80 kg')
    expect(second.textContent).toContain('MT-027')
    expect(second.textContent).toContain('2nd choice')
  })

  it('links every suggestion to its reservation page', { meta: { requirements: ['MT-36'] } }, async () => {
    mockRecommend()
    render(<RecommendPage />)
    await search()

    expect((await screen.findByRole('link', { name: 'Reserve recommendation' })).getAttribute('href')).toBe('/vehicles/24/reserve')
    expect(screen.getByRole('link', { name: 'Reserve MT-027' }).getAttribute('href')).toBe('/vehicles/27/reserve')
  })

  it('shows why the search failed', async () => {
    mockRecommend([500, { message: 'Server error' }])
    render(<RecommendPage />)
    await search()

    expect((await screen.findByRole('alert')).textContent).toBe('Server error')
    expect(screen.queryByRole('heading', { name: /options for your task/ })).toBeNull()
  })

  it('shows the reason no vehicle fits', { meta: { requirements: ['MT-36'] } }, async () => {
    mockRecommend([200, none(['loadKg'], 'No available vehicle can carry 120 kg.')])
    render(<RecommendPage />)
    await search('120', '18')

    expect(await screen.findByRole('heading', { name: 'No suitable vehicle available' })).toBeTruthy()
    expect(screen.getByText('No available vehicle can carry 120 kg.')).toBeTruthy()
  })

  it('takes the worker back to the requirement to adjust', async () => {
    mockRecommend([200, none(['distanceKm'], 'No available vehicle can cover 60 km.')])
    render(<RecommendPage />)
    await search('40', '60')
    await userEvent.click(await screen.findByRole('button', { name: 'Adjust load and distance' }))

    expect(document.activeElement).toBe(input(/^Total distance/))
  })

  it('shows it is searching while waiting', async () => {
    mockApi((url) => (url === '/api/hubs' ? [200, HUBS] : new Promise<Response>(() => {})))
    render(<RecommendPage />)
    await search()
    expect(within(screen.getByRole('form')).getByRole('button', { name: 'Searching…' })).toHaveProperty('disabled', true)
  })
})

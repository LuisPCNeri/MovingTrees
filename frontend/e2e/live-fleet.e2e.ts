import { createServer, type ServerResponse } from 'node:http'
import type { AddressInfo } from 'node:net'
import { expect, test, type Page } from '@playwright/test'
import { cover } from './xray'

const EBIKE = {
  id: 12,
  uniqueSerial: 'MT-EB-02',
  status: 'AVAILABLE',
  hub: { id: 1, name: 'Parque Central' },
  batteryPercent: 80,
  latitude: 40.6405,
  longitude: -8.6538,
  locked: true,
  lastSeenAt: '2026-12-09T10:00:00Z',
}

/**
 * page.route can only answer with a finished body, so the stream comes from a small local SSE server instead:
 * GET /api/fleet/live answers `fleet`, and `publish` sends a vehicle-update to every open stream, like the backend.
 */
async function mockLiveFleetApi(page: Page, fleet: (typeof EBIKE)[]) {
  const streams = new Set<ServerResponse>()
  let nextId = 0
  const server = createServer((req, res) => {
    res.writeHead(200, { 'Content-Type': 'text/event-stream', 'Cache-Control': 'no-cache' })
    res.write(': connected\n\n')
    streams.add(res)
    req.on('close', () => streams.delete(res))
  })
  await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve))
  const { port } = server.address() as AddressInfo

  await page.route('**/api/fleet/live', (route) => route.fulfill({ json: fleet }))
  await page.route('**/api/fleet/live/stream', (route) => route.continue({ url: `http://127.0.0.1:${port}/stream` }))

  return {
    publish(vehicle: typeof EBIKE) {
      for (const res of streams) res.write(`id: ${++nextId}\nevent: vehicle-update\ndata: ${JSON.stringify(vehicle)}\n\n`)
    },
    /** ends every open stream, as when the backend restarts */
    drop() {
      for (const res of streams) res.destroy()
    },
    close() {
      server.closeAllConnections()
      return new Promise((resolve) => server.close(resolve))
    },
  }
}
let api: Awaited<ReturnType<typeof mockLiveFleetApi>>
test.afterEach(() => api.close())

const battery = (page: Page, serial: string) =>
  page
    .getByRole('row', { name: new RegExp(serial) })
    .getByRole('cell')
    .nth(3)

test('a battery event published during the test changes the displayed value without a reload', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-44')
  api = await mockLiveFleetApi(page, [EBIKE])
  let loads = 0
  page.on('load', () => loads++)

  await page.goto('/fleet/live')
  await expect(battery(page, 'MT-EB-02')).toHaveText('80%')
  await expect(page.getByRole('status')).toHaveText('Live')

  api.publish({ ...EBIKE, batteryPercent: 42, lastSeenAt: '2026-12-09T10:05:00Z' })

  await expect(battery(page, 'MT-EB-02')).toHaveText('42%')
  expect(loads).toBe(1)
})

test('reconnects after the stream drops and keeps receiving updates', async ({ page }, testInfo) => {
  cover(testInfo, 'MT-44')
  api = await mockLiveFleetApi(page, [EBIKE])
  await page.goto('/fleet/live')
  await expect(page.getByRole('status')).toHaveText('Live')

  api.drop()
  await expect(page.getByRole('status')).toHaveText('Reconnecting…')
  await expect(page.getByRole('status')).toHaveText('Live', { timeout: 10_000 })

  api.publish({ ...EBIKE, batteryPercent: 42, locked: false, lastSeenAt: '2026-12-09T10:05:00Z' })
  await expect(battery(page, 'MT-EB-02')).toHaveText('42%')
  await expect(page.getByRole('row', { name: /MT-EB-02/ })).toContainText('Unlocked')
})

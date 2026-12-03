import type { Page } from '@playwright/test'

/** Answers a paged GET like the backend: keeps the items that match the query, then returns the requested page. */
export async function routePaged<T>(page: Page, url: string, items: T[], matches: (item: T, query: URLSearchParams) => boolean) {
  await page.route(url, (route) => {
    const query = new URL(route.request().url()).searchParams
    const found = items.filter((item) => matches(item, query))
    const size = Number(query.get('size') ?? 20)
    const number = Number(query.get('page') ?? 0)
    return route.fulfill({
      json: {
        content: found.slice(number * size, (number + 1) * size),
        page: number,
        size,
        totalElements: found.length,
        totalPages: Math.ceil(found.length / size),
      },
    })
  })
}

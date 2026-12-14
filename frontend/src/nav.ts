/** Sends the app to `to` without a full page load, then tells App to re-render. */
export function navigate(to: string) {
  if (typeof location === 'undefined') return
  const url = new URL(to, location.origin)
  if (url.origin !== location.origin) {
    location.assign(to)
    return
  }
  history.pushState({}, '', url.pathname + url.search + url.hash)
  window.dispatchEvent(new PopStateEvent('popstate'))
}

/** True for a normal left click that we are allowed to take over. */
export function takesOverClick(e: MouseEvent) {
  if (e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return false
  const link = (e.target as Element | null)?.closest?.('a')
  if (!link || (link.target && link.target !== '_self') || link.hasAttribute('download')) return false
  const href = link.getAttribute('href')
  return !!href && !href.startsWith('#') && !/^[a-z]+:/i.test(href) && !href.startsWith('//')
}

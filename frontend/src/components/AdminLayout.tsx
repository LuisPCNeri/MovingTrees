import { useContext, useEffect, useRef, useState, type ReactNode } from 'react'
import {
  Bike,
  ChartColumn,
  CalendarDays,
  ClockArrowLeft,
  Command,
  LayoutGrid,
  Leaf,
  LogOut,
  HeartPulse,
  MapPin,
  Menu,
  Navigation,
  Search,
  SlidersVertical,
  Sparkles,
  TriangleExclamationPoint,
  Users,
  Wallet,
  Wrench,
  X,
  type LucideIcon,
} from 'lucide-react'
import { NotificationBell } from './NotificationBell'
import { SessionContext } from './session'
import { navigate } from '../nav'
import { logOut, rolesFor } from '../api/auth'
import { ROLE_LABELS, type ApiError, type Role } from '../api/users'

type Nav = [label: string, icon: LucideIcon, href: string][]

/** The sidebar of each role: only pages that role can open, so it never shows a link that leads to Access restricted. */
const ROLE_NAV: Record<Role, Nav> = {
  MUNICIPAL_ADMINISTRATOR: [
    ['Users', Users, '/admin/users'],
    ['Rules and rates', SlidersVertical, '/admin/rules'],
    ['Payments', Wallet, '/admin/payments'],
    ['Analytics', ChartColumn, '/admin/dashboard'],
    ['System health', HeartPulse, '/admin/system-health'],
  ],
  FLEET_OPERATOR: [
    ['Overview', LayoutGrid, '/fleet/dashboard'],
    ['Vehicles', Bike, '/fleet/vehicles'],
    ['Hubs', MapPin, '/hubs'],
    ['Maintenance', Wrench, '/maintenance'],
  ],
  FIELD_WORKER: [
    ['Vehicles', Leaf, '/vehicles'],
    ['Recommendations', Sparkles, '/recommend'],
    ['My reservations', CalendarDays, '/reservations'],
    ['Active trip', Navigation, '/trips/active'],
    ['Trip history', ClockArrowLeft, '/trips'],
    ['Report a problem', TriangleExclamationPoint, '/report-problem'],
  ],
  FIELD_TECHNICIAN: [['My repairs', Wrench, '/tech/tickets']],
  CLIENT_MANAGER: [],
  PLATFORM_ADMIN: [],
}

/** Pages that are not in the sidebar but can be reached from the search palette. */
const MORE: Partial<Record<Role, [label: string, href: string][]>> = {
  MUNICIPAL_ADMINISTRATOR: [
    ['Create user', '/admin/users/new'],
    ['Rules history', '/admin/rules/history'],
    ['Payment settings', '/admin/payments/config'],
  ],
  FLEET_OPERATOR: [
    ['Live fleet', '/fleet/live'],
    ['Vehicle types', '/fleet/vehicle-types'],
    ['Register vehicle', '/fleet/vehicles/new'],
    ['Hub occupancy', '/hubs/overview'],
    ['Occupancy alerts', '/alerts'],
    ['Register hub', '/hubs/new'],
    ['New maintenance ticket', '/maintenance/new'],
  ],
}

interface Props {
  active: string
  breadcrumb: string
  children: ReactNode
}

export function AdminLayout(props: Props) {
  return <Shell {...props} />
}

export function FieldWorkerLayout(props: Props) {
  return <Shell role="FIELD_WORKER" {...props} />
}

export function TechnicianLayout(props: Props) {
  return <Shell role="FIELD_TECHNICIAN" {...props} />
}

/**
 * The sidebar follows the signed-in role. Until the session is known it follows the role the current page is for
 * when only one role can open it (otherwise the layout's own role), and is empty rather than mixing roles.
 */
function Shell({ role: layoutRole, active, breadcrumb, children }: Props & { role?: Role }) {
  const session = useContext(SessionContext)
  const pageRoles = rolesFor(location.pathname)
  const role = session?.role ?? (pageRoles?.length === 1 ? pageRoles[0] : layoutRole)
  const nav = role ? ROLE_NAV[role] : []
  const [menu, setMenu] = useState(false)
  const [palette, setPalette] = useState(false)
  const menuButton = useRef<HTMLButtonElement>(null)
  const closeButton = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        setPalette((open) => !open)
      } else if (e.key === 'Escape') setMenu(false)
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])

  // the drawer takes focus while open on a phone and gives it back to the menu button when it closes
  const wasOpen = useRef(false)
  useEffect(() => {
    if (menu) closeButton.current?.focus()
    else if (wasOpen.current) menuButton.current?.focus()
    wasOpen.current = menu
  }, [menu])

  const pages: [string, string][] = [...nav.map(([label, , href]): [string, string] => [label, href]), ...((role && MORE[role]) ?? [])]

  return (
    <div className="relative flex min-h-screen">
      {menu && (
        <button
          type="button"
          aria-label="Close menu"
          tabIndex={-1}
          onClick={() => setMenu(false)}
          className="fixed inset-0 z-40 bg-forest/40 backdrop-blur-[2px] md:hidden"
        />
      )}

      <aside
        aria-label="Main menu"
        className={`fixed inset-y-0 left-0 z-50 flex w-72 shrink-0 flex-col overflow-hidden bg-forest text-white shadow-[20px_0_60px_-30px_rgb(14_58_42/0.7)] transition-transform duration-300 ease-out md:sticky md:top-0 md:h-screen md:w-64 md:translate-x-0 md:shadow-none ${
          menu ? 'translate-x-0' : 'max-md:invisible -translate-x-full'
        }`}
      >
        <LeafPattern />

        <div className="relative flex items-center justify-between px-5 py-6">
          <p className="flex items-center gap-2.5 text-lg font-bold tracking-tight">
            <span className="grid size-9 place-items-center rounded-full border border-white/15 bg-white/10 text-mint">
              <Leaf className="size-4.5" aria-hidden />
            </span>
            MovingTrees
          </p>
          <button
            ref={closeButton}
            type="button"
            aria-label="Close menu"
            onClick={() => setMenu(false)}
            className="grid size-9 place-items-center rounded-full text-white/75 hover:bg-white/10 hover:text-white md:hidden"
          >
            <X className="size-4" aria-hidden />
          </button>
        </div>

        <div className="relative mx-5 rounded-2xl border border-white/10 bg-white/[0.06] px-4 py-3.5">
          <p className="flex items-center gap-2 text-[0.65rem] font-bold tracking-[0.2em] text-mint uppercase">
            <span className="size-1.5 rounded-full bg-leaf shadow-[0_0_10px_var(--color-leaf)]" aria-hidden />
            {role ? ROLE_LABELS[role] : 'MovingTrees'}
          </p>
          {session && (
            <>
              <p className="mt-1.5 truncate text-sm font-semibold text-white/90">{session.name}</p>
              <SignOut />
            </>
          )}
        </div>

        <nav aria-label="Sections" className="relative mt-6 flex flex-1 flex-col gap-1 overflow-y-auto px-4 pb-6">
          {nav.map(([item, Icon, href]) => {
            const current = item === active
            return (
              <a
                key={item}
                href={href}
                aria-current={current ? 'page' : undefined}
                onClick={() => setMenu(false)}
                className={`group relative flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-sm transition-colors ${
                  current
                    ? 'bg-mint font-bold text-forest shadow-[0_10px_26px_-16px_rgb(0_0_0/0.8)]'
                    : 'font-medium text-white/80 hover:bg-white/10 hover:text-white'
                }`}
              >
                {current && <span aria-hidden className="absolute top-1/2 -left-1 h-6 w-1 -translate-y-1/2 rounded-full bg-gold" />}
                <Icon className={`size-4 shrink-0 ${current ? 'text-forest' : 'text-white/55 group-hover:text-mint'}`} aria-hidden />
                {item}
              </a>
            )
          })}
        </nav>
      </aside>

      <div className="relative flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-16 items-center gap-3 border-b border-line/70 bg-canvas/85 px-4 backdrop-blur-xl md:px-8">
          <button
            ref={menuButton}
            type="button"
            aria-label="Open menu"
            aria-expanded={menu}
            onClick={() => setMenu(true)}
            className="grid size-10 place-items-center rounded-xl border border-line bg-paper text-forest shadow-sm md:hidden"
          >
            <Menu className="size-4" aria-hidden />
          </button>

          <p className="min-w-0 flex-1 truncate text-xs font-bold tracking-[0.12em] text-slate-600 uppercase">{breadcrumb}</p>

          {pages.length > 0 && (
            <button
              type="button"
              aria-label="Search pages"
              aria-keyshortcuts="Control+K Meta+K"
              onClick={() => setPalette(true)}
              className="flex size-10 items-center justify-center gap-2 rounded-xl border border-line bg-paper/80 text-xs font-semibold text-slate-600 shadow-sm transition-colors hover:border-brand/30 hover:text-forest sm:w-auto sm:py-2 sm:pr-2 sm:pl-3"
            >
              <Search className="size-4 sm:size-3.5" aria-hidden />
              <span className="hidden sm:inline">Search</span>
              <kbd className="hidden rounded-md border border-line bg-canvas px-1.5 py-0.5 font-sans text-[0.65rem] font-bold text-slate-600 sm:inline">
                Ctrl K
              </kbd>
            </button>
          )}

          <NotificationBell />
        </header>

        <main id="content" className="relative flex-1 px-4 py-6 md:px-8 md:py-8">
          {children}
        </main>
      </div>

      {palette && (
        <CommandPalette
          pages={pages}
          onClose={() => setPalette(false)}
          onGo={(href) => {
            setPalette(false)
            navigate(href)
          }}
        />
      )}
    </div>
  )
}

/** Ends the session and returns to sign in; if the backend can't be reached the session may still be open, so it stays. */
function SignOut() {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function signOut() {
    setBusy(true)
    setError(null)
    try {
      await logOut()
      navigate('/')
    } catch (err) {
      // 401: the session had already ended, which is what signing out wants anyway
      if ((err as ApiError).status === 401) navigate('/')
      else setError(`Could not sign out: ${(err as ApiError).message}`)
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <button
        type="button"
        disabled={busy}
        onClick={() => void signOut()}
        className="mt-3 flex items-center gap-2 rounded-lg text-xs font-semibold text-white/80 transition-colors hover:text-white disabled:opacity-60"
      >
        <LogOut className="size-3.5" aria-hidden />
        {busy ? 'Signing out…' : 'Sign out'}
      </button>
      {error && (
        <p role="alert" className="mt-2 text-xs text-red-200">
          {error}
        </p>
      )}
    </>
  )
}

function CommandPalette({ pages, onClose, onGo }: { pages: [string, string][]; onClose: () => void; onGo: (href: string) => void }) {
  const [query, setQuery] = useState('')
  const input = useRef<HTMLInputElement>(null)
  const results = pages.filter(([label]) => label.toLowerCase().includes(query.trim().toLowerCase()))

  useEffect(() => {
    // focus goes back to whatever opened the palette
    const opener = document.activeElement as HTMLElement | null
    input.current?.focus()
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => {
      window.removeEventListener('keydown', onKey)
      opener?.focus()
    }
  }, [onClose])

  return (
    <div className="fixed inset-0 z-[60] flex items-start justify-center px-4 pt-[12vh]">
      <button
        type="button"
        aria-label="Close search"
        tabIndex={-1}
        onClick={onClose}
        className="absolute inset-0 bg-forest/45 backdrop-blur-sm"
      />
      <div
        role="dialog"
        aria-modal="true"
        aria-label="Search pages"
        className="fade-in relative w-full max-w-xl overflow-hidden rounded-2xl border border-line bg-paper shadow-[0_40px_120px_-30px_rgb(14_58_42/0.6)]"
      >
        <form
          onSubmit={(e) => {
            e.preventDefault()
            if (results[0]) onGo(results[0][1])
          }}
          className="flex items-center gap-3 border-b border-line px-4"
        >
          <Command className="size-4 text-slate-500" aria-hidden />
          <input
            ref={input}
            type="search"
            aria-label="Page name"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Jump to a page…"
            className="h-14 min-w-0 flex-1 bg-transparent text-sm font-medium text-ink outline-none placeholder:text-slate-500"
          />
          <kbd className="rounded-md border border-line bg-canvas px-1.5 py-0.5 text-[0.65rem] font-bold text-slate-600">Esc</kbd>
        </form>
        <ul className="max-h-80 overflow-y-auto p-2">
          {results.length === 0 ? (
            <li className="px-3 py-8 text-center text-sm text-slate-600">No page matches “{query}”.</li>
          ) : (
            results.map(([label, href]) => (
              <li key={href}>
                <button
                  type="button"
                  onClick={() => onGo(href)}
                  className="flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left text-sm transition-colors hover:bg-mint/40 focus-visible:bg-mint/40"
                >
                  <span className="grid size-7 place-items-center rounded-lg border border-line bg-canvas/60 text-brand">
                    <Search className="size-3" aria-hidden />
                  </span>
                  <span className="font-semibold text-forest">{label}</span>
                  <span className="ml-auto text-xs text-slate-500">{href}</span>
                </button>
              </li>
            ))
          )}
        </ul>
      </div>
    </div>
  )
}

/** Faint foliage linework behind the sidebar. */
function LeafPattern() {
  return (
    <div aria-hidden className="pointer-events-none absolute inset-0 overflow-hidden">
      <span className="absolute -top-24 -right-24 size-72 rounded-full border border-mint/10" />
      <span className="absolute -top-16 -right-16 size-56 rounded-full border border-mint/10" />
      <span className="absolute -bottom-32 -left-20 size-80 rounded-full border border-gold/10" />
      <svg viewBox="0 0 200 200" className="absolute right-0 bottom-28 h-56 w-56 text-mint/10" fill="none">
        <path d="M20 180C60 150 80 110 95 60c4-14 6-28 5-42" stroke="currentColor" strokeWidth="1.5" />
        <path d="M84 92c-26 2-42-12-48-32 24-2 43 8 48 32Z" stroke="currentColor" strokeWidth="1.2" />
        <path d="M95 60c20-6 32-20 34-40-22 2-34 16-34 40Z" stroke="currentColor" strokeWidth="1.2" />
        <path d="M78 124c-22 0-38-12-44-32 22-1 39 11 44 32Z" stroke="currentColor" strokeWidth="1.2" />
      </svg>
      <span className="absolute inset-0 bg-gradient-to-b from-transparent via-forest/20 to-forest/60" />
    </div>
  )
}

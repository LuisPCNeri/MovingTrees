import type { ReactNode } from 'react'
import { NotificationBell } from './NotificationBell'
import {
  Bike,
  CalendarDays,
  ChartColumn,
  ClockArrowLeft,
  LayoutGrid,
  Leaf,
  HeartPulse,
  MapPin,
  Navigation,
  SlidersVertical,
  Sparkles,
  TriangleExclamationPoint,
  Users,
  Wallet,
  Wrench,
  type LucideIcon,
} from 'lucide-react'

// sections without an href have no page yet and show as plain text
type Nav = [label: string, icon: LucideIcon, href?: string][]

const ADMIN_NAV: Nav = [
  ['Overview', LayoutGrid, '/fleet/dashboard'],
  ['Vehicles', Bike, '/fleet/vehicles'],
  ['Hubs', MapPin, '/hubs'],
  ['Maintenance', Wrench, '/maintenance'],
  ['Users', Users, '/admin/users'],
  ['Rules and rates', SlidersVertical],
  ['Payments', Wallet, '/admin/payments'],
  ['Analytics', ChartColumn, '/admin/dashboard'],
  ['System health', HeartPulse, '/admin/system-health'],
]

const FIELD_WORKER_NAV: Nav = [
  ['Vehicles', Leaf, '/vehicles'],
  ['Recommendations', Sparkles, '/recommend'],
  ['My reservations', CalendarDays, '/reservations'],
  ['Active trip', Navigation, '/trips/active'],
  ['Trip history', ClockArrowLeft, '/trips'],
  ['Report a problem', TriangleExclamationPoint, '/report-problem'],
]

const TECHNICIAN_NAV: Nav = [['My repairs', Wrench, '/tech/tickets']]

interface Props {
  active: string
  breadcrumb: string
  children: ReactNode
}

export function AdminLayout(props: Props) {
  return <Shell nav={ADMIN_NAV} area="Fleet management" {...props} />
}

export function FieldWorkerLayout(props: Props) {
  return <Shell nav={FIELD_WORKER_NAV} area="Field worker" {...props} />
}

export function TechnicianLayout(props: Props) {
  return <Shell nav={TECHNICIAN_NAV} area="Technician" {...props} />
}

function Shell({ nav, area, active, breadcrumb, children }: Props & { nav: Nav; area: string }) {
  return (
    <div className="flex min-h-screen bg-canvas text-slate-900">
      <aside className="sticky top-0 hidden h-screen w-60 shrink-0 flex-col bg-forest px-3 py-7 text-white md:flex">
        <p className="flex items-center gap-2 px-3 text-xl font-semibold">
          <Leaf className="size-5" aria-hidden />
          MovingTrees
        </p>
        <p className="mt-10 px-3 text-xs font-medium tracking-wide uppercase">{area}</p>
        <nav aria-label="Sections" className="mt-5 flex flex-col gap-1.5">
          {nav.map(([item, Icon, href]) => {
            const current = item === active
            const Item = href ? 'a' : 'span'
            return (
              <Item
                key={item}
                href={href}
                aria-current={current ? 'page' : undefined}
                className={`flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm ${
                  current ? 'bg-mint font-medium text-forest' : 'text-white/90'
                } ${href && !current ? 'hover:bg-white/10' : ''}`}
              >
                <Icon className="size-4" aria-hidden />
                {item}
              </Item>
            )
          })}
        </nav>
        <div className="mt-auto px-3">
          <p className="text-xs font-medium tracking-wide uppercase">Municipality of Aveiro</p>
          <p className="mt-4 text-xs text-white/90">Sustainable operations</p>
        </div>
      </aside>
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex h-16 items-center border-b border-slate-200 bg-white px-4 text-xs text-slate-600 md:px-8">
          {breadcrumb}
          <NotificationBell />
        </header>
        <main className="flex-1 px-4 py-6 md:px-8">{children}</main>
      </div>
    </div>
  )
}

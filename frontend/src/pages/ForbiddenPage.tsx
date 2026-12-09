import { Leaf } from 'lucide-react'

export function ForbiddenPage() {
  return (
    <main className="flex min-h-screen items-center justify-center bg-canvas p-4 text-slate-900">
      <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <p className="flex items-center gap-2 font-semibold text-forest">
          <Leaf className="size-4" aria-hidden />
          MovingTrees
        </p>
        <h1 className="mt-6 text-2xl font-bold tracking-tight">Access restricted</h1>
        <p className="mt-3 text-sm text-slate-600">Your account can't open this page, or your session has ended.</p>
        <a href="/" className="mt-6 inline-block text-sm font-semibold text-brand hover:underline">
          Sign in with another account
        </a>
      </div>
    </main>
  )
}

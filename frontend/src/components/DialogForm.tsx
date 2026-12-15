import { useEffect, useId, useRef, type FormEvent, type ReactNode } from 'react'
import { X } from 'lucide-react'
import { Banner } from './form'
import { BUTTON_PRIMARY, BUTTON_SECONDARY } from './styles'

interface Props {
  title: string
  /** form-level error, shown under the title */
  error?: string | null
  saving: boolean
  /** submit button text; "Saving…" replaces it while saving */
  submitLabel: string
  onSubmit: (e: FormEvent<HTMLFormElement>) => void
  onChange?: (e: FormEvent<HTMLFormElement>) => void
  /** Cancel and Escape */
  onClose: () => void
  children: ReactNode
}

/** A form in a modal over the page, with the submit and Cancel buttons shared by our dialogs. */
export function DialogForm({ title, error, saving, submitLabel, onSubmit, onChange, onClose, children }: Props) {
  const heading = useId()
  const dialog = useRef<HTMLDialogElement>(null)

  // a native modal: the browser moves focus into it, keeps it there and turns Escape into a cancel event
  useEffect(() => {
    // StrictMode runs this twice on the same element in development
    if (!dialog.current?.open) dialog.current?.showModal()
  }, [])

  return (
    <dialog
      ref={dialog}
      aria-labelledby={heading}
      onCancel={(e) => {
        e.preventDefault()
        onClose()
      }}
      className="m-auto w-[calc(100%-2rem)] max-w-lg overflow-hidden rounded-2xl border border-line bg-paper p-0 shadow-[0_40px_120px_-30px_rgb(14_58_42/0.55)] backdrop:bg-forest/45 backdrop:backdrop-blur-[3px]"
    >
      <div aria-hidden className="h-1 w-full bg-gradient-to-r from-forest via-brand to-gold" />
      <form onSubmit={onSubmit} onChange={onChange} noValidate className="p-6">
        <div className="flex items-start justify-between gap-4">
          <h2 id={heading} className="text-2xl text-forest">
            {title}
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="grid size-8 shrink-0 place-items-center rounded-full text-slate-500 transition-colors hover:bg-canvas hover:text-forest"
          >
            <X className="size-4" aria-hidden />
          </button>
        </div>
        {error && <Banner tone="error">{error}</Banner>}
        {children}
        <div className="mt-8 flex flex-wrap gap-3">
          <button type="submit" disabled={saving} className={BUTTON_PRIMARY}>
            {saving ? 'Saving…' : submitLabel}
          </button>
          <button type="button" onClick={onClose} className={BUTTON_SECONDARY}>
            Cancel
          </button>
        </div>
      </form>
    </dialog>
  )
}

import { useEffect, useId, useRef, type FormEvent, type ReactNode } from 'react'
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
      className="m-auto w-[calc(100%-2rem)] max-w-lg rounded-xl border border-slate-200 bg-white p-6 shadow-lg backdrop:bg-slate-900/40"
    >
      <form onSubmit={onSubmit} onChange={onChange} noValidate>
        <h2 id={heading} className="text-lg font-semibold">
          {title}
        </h2>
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

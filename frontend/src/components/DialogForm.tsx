import { useId, type FormEvent, type ReactNode } from 'react'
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
  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
      onKeyDown={(e) => e.key === 'Escape' && onClose()}
    >
      <form
        role="dialog"
        aria-modal="true"
        aria-labelledby={heading}
        onSubmit={onSubmit}
        onChange={onChange}
        noValidate
        className="w-full max-w-lg rounded-xl border border-slate-200 bg-white p-6 shadow-lg"
      >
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
    </div>
  )
}

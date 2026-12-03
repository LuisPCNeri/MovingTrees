import { useId, type ReactNode } from 'react'
import { BUTTON_DANGER, BUTTON_SECONDARY } from './styles'

/** Inline "are you sure?" box for an action that can't be undone from here. */
export function ConfirmBox(props: { children: ReactNode; confirmLabel: string; onConfirm: () => void; onCancel: () => void }) {
  const text = useId()
  return (
    <div role="alertdialog" aria-labelledby={text} className="mt-4 rounded-lg border border-red-200 bg-red-50 p-4">
      <p id={text} className="text-sm text-red-900">
        {props.children}
      </p>
      <div className="mt-4 flex flex-wrap gap-3">
        <button type="button" onClick={props.onConfirm} className={`${BUTTON_DANGER} bg-red-700 text-white hover:bg-red-800`}>
          {props.confirmLabel}
        </button>
        <button type="button" onClick={props.onCancel} className={BUTTON_SECONDARY}>
          Cancel
        </button>
      </div>
    </div>
  )
}

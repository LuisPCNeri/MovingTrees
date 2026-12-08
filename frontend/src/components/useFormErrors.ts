import { useState, type FormEvent } from 'react'
import type { ApiError } from '../api/users'

type Errors<K extends string> = Partial<Record<K, string>>

/**
 * Field errors, a form-level error and the saving flag shared by our forms.
 * Errors are keyed by the backend request fields, so server field errors land on the same inputs.
 * `taken` is the field whose 409 means "already exists", and the message shown on it.
 */
export function useFormErrors<K extends string>(validate: (form: FormData) => Errors<K>, taken: [field: NoInfer<K>, message: string]) {
  const [errors, setErrors] = useState<Errors<K>>({})
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  /** Submit handler: runs `save` only once every field is valid, and shows what the server refuses. */
  const onSubmit = (save: (data: FormData) => Promise<void>) => (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault()
    const data = new FormData(e.currentTarget)
    const found = validate(data)
    setErrors(found)
    setError(null)
    if (Object.keys(found).length) return
    setSaving(true)
    save(data)
      .catch((err: ApiError) => {
        const fieldErrors = err.fieldErrors ?? {}
        if (err.status === 409 && fieldErrors[taken[0]]) setErrors({ [taken[0]]: taken[1] } as Errors<K>)
        else if (Object.keys(fieldErrors).length) setErrors(fieldErrors as Errors<K>)
        else setError(err.message)
      })
      .finally(() => setSaving(false))
  }

  // a field stops being highlighted as soon as it is changed
  function clearError(e: FormEvent<HTMLFormElement>) {
    const name = (e.target as Element).getAttribute('name')
    setErrors(Object.fromEntries(Object.entries(errors).filter(([key]) => key !== name)) as Errors<K>)
  }

  return { errors, error, saving, onSubmit, clearError }
}

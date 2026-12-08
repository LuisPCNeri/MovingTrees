import 'vitest'

declare module 'vitest' {
  interface TaskMeta {
    requirements?: string[]
  }
}

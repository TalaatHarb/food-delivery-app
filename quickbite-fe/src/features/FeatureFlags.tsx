import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'

/* oxlint-disable react/only-export-components -- Context hook is exported with its provider. */
export type Flags = Record<string, boolean>

type FeatureFlagsValue = { flags: Flags, refresh: () => void }

const FeatureFlagsContext = createContext<FeatureFlagsValue | null>(null)

export function isFlags(value: unknown): value is Flags {
  return typeof value === 'object' && value !== null && !Array.isArray(value) &&
    Object.values(value).every(item => typeof item === 'boolean')
}

/** Loads the feature flags once at startup. Features stay off until the flags are known. */
export function FeatureFlagsProvider({ children }: { children: ReactNode }) {
  const [flags, setFlags] = useState<Flags>({})
  const [reload, setReload] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    fetch('/api/features', { signal: controller.signal }).then(async response => {
      if (!response.ok) throw new Error(`Feature flags are unavailable (${response.status})`)
      const value: unknown = await response.json()
      if (!isFlags(value)) throw new Error('The server returned invalid feature flags')
      if (!controller.signal.aborted) setFlags(value)
    }).catch((reason: unknown) => {
      if (!controller.signal.aborted) console.warn('Unable to load feature flags', reason)
    })
    return () => controller.abort()
  }, [reload])

  return <FeatureFlagsContext value={{ flags, refresh: () => setReload(value => value + 1) }}>
    {children}
  </FeatureFlagsContext>
}

export function useFeatureFlags() {
  const value = useContext(FeatureFlagsContext)
  if (!value) throw new Error('useFeatureFlags must be used within FeatureFlagsProvider')
  return value
}

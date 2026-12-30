import { useEffect, useRef, useState, type FormEvent } from 'react'
import { adminRequest, isRecord } from '../admin/adminApi'
import { AdminGate } from '../admin/AdminGate'
import { UiSwitch, UiTextInput } from '../components/form-controls'
import { UiAlert, UiButton, UiCard, UiStack, UiText, UiTitle } from '../components/ui'

type Flags = Record<string, boolean>

function isFlags(value: unknown): value is Flags {
  return isRecord(value) && Object.values(value).every(item => typeof item === 'boolean')
}

export default function AdminFeaturesPage() {
  return <AdminGate>{token => <FeatureFlags token={token} />}</AdminGate>
}

function FeatureFlags({ token }: { token: string }) {
  const [flags, setFlags] = useState<Flags | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const [name, setName] = useState('')
  const submitting = useRef(false)

  const [reload, setReload] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    adminRequest('/api/features', null, { signal: controller.signal }).then(value => {
      if (!isFlags(value)) throw new Error('The server returned invalid feature flags')
      if (controller.signal.aborted) return
      setFlags(value)
      setError(null)
    }).catch((reason: unknown) => {
      if (controller.signal.aborted) return
      setError(reason instanceof Error ? reason.message : 'Unable to load feature flags')
    })
    return () => controller.abort()
  }, [reload])

  async function change(action: () => Promise<unknown>, success: string) {
    if (submitting.current) return
    submitting.current = true
    setBusy(true)
    setMessage('')
    setError(null)
    try {
      await action()
      setReload(value => value + 1)
      setMessage(success)
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Unable to save the feature flag')
    } finally {
      submitting.current = false
      setBusy(false)
    }
  }

  function toggle(flag: string, enabled: boolean) {
    void change(() => adminRequest(`/api/admin/features/${encodeURIComponent(flag)}`, token,
      { method: 'PUT', body: JSON.stringify({ enabled }) }), `${flag} is now ${enabled ? 'on' : 'off'}.`)
  }

  function add(event: FormEvent) {
    event.preventDefault()
    const flag = name.trim().toUpperCase()
    void change(async () => {
      await adminRequest('/api/admin/features', token, { method: 'POST', body: JSON.stringify({ name: flag, enabled: false }) })
      setName('')
    }, `${flag} was added and is off.`)
  }

  return <section aria-labelledby="admin-features-heading">
    <UiStack gap="lg">
      <UiTitle id="admin-features-heading" order={1}>Feature flags</UiTitle>
      <UiText>Turn features on or off without a deployment. Changes apply to everyone immediately.</UiText>
      {error && <UiAlert role="alert" color="red" title="Feature flags">{error}</UiAlert>}
      {message && <UiAlert role="status" color="green" title="Saved">{message}</UiAlert>}
      {!flags && !error && <p role="status">Loading feature flags...</p>}
      {flags && (Object.keys(flags).length === 0 ? <UiText>No feature flags yet.</UiText> :
        <UiStack id="admin-features-list" component="ul" gap="sm" style={{ listStyle: 'none', padding: 0, margin: 0 }}>
          {Object.entries(flags).map(([flag, enabled]) => <li key={flag}>
            <UiCard withBorder padding="sm">
              <UiSwitch id={`admin-feature-${flag}`} label={flag} checked={enabled} disabled={busy}
                description={enabled ? 'On' : 'Off'} onChange={event => toggle(flag, event.currentTarget.checked)} />
            </UiCard>
          </li>)}
        </UiStack>)}
      <form onSubmit={add} aria-labelledby="admin-feature-add-heading">
        <UiStack gap="sm">
          <UiTitle id="admin-feature-add-heading" order={2} size="h3">Add a feature flag</UiTitle>
          <UiTextInput id="admin-feature-name" label="Flag name" value={name} required maxLength={100}
            pattern="[A-Za-z][A-Za-z0-9_]*" description="Letters, digits and underscores; stored in capitals. New flags start off."
            onChange={event => setName(event.currentTarget.value)} />
          <UiButton id="admin-feature-add" type="submit" disabled={busy || !name.trim()}>Add flag</UiButton>
        </UiStack>
      </form>
    </UiStack>
  </section>
}

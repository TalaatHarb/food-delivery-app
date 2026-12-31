import { useEffect, useRef, useState } from 'react'
import { adminRequest, isRecord } from '../admin/adminApi'
import { AdminGate } from '../admin/AdminGate'
import { sections } from '../admin/assistantSections'
import { SettingsField, type Json } from '../admin/SettingsFields'
import { UiAccordion, UiAccordionItem } from '../components/UiAccordion'
import { UiAlert, UiButton, UiGroup, UiStack, UiText, UiTitle } from '../components/ui'

type Stored = { version: number; updatedAt: string; settings: Json }

function isStored(value: unknown): value is Stored {
  return isRecord(value) && Number.isSafeInteger(value.version) && typeof value.updatedAt === 'string' && isRecord(value.settings)
}

export default function AdminAssistantPage() {
  return <AdminGate>{token => <AssistantSettings token={token} />}</AdminGate>
}

function AssistantSettings({ token }: { token: string }) {
  const [stored, setStored] = useState<Stored | null>(null)
  const [draft, setDraft] = useState<Json | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const [retry, setRetry] = useState(0)
  const submitting = useRef(false)

  useEffect(() => {
    const controller = new AbortController()
    adminRequest('/api/admin/assistant/settings', token, { signal: controller.signal }).then(value => {
      if (!isStored(value)) throw new Error('The server returned invalid assistant settings')
      if (controller.signal.aborted) return
      setStored(value)
      setDraft(value.settings)
      setError(null)
    }).catch((reason: unknown) => {
      if (controller.signal.aborted) return
      setError(reason instanceof Error ? reason.message : 'Unable to load assistant settings')
    })
    return () => controller.abort()
  }, [token, retry])

  function set(section: string, key: string, value: unknown) {
    setMessage('')
    setDraft(current => {
      if (!current) return current
      if (section === 'skills') return { ...current, skills: value }
      const existing = isRecord(current[section]) ? current[section] : {}
      return { ...current, [section]: { ...existing, [key]: value } }
    })
  }

  async function save() {
    if (!stored || !draft || submitting.current) return
    submitting.current = true
    setBusy(true)
    setError(null)
    setMessage('')
    try {
      const value = await adminRequest('/api/admin/assistant/settings', token, {
        method: 'PUT', body: JSON.stringify({ settings: draft, expectedVersion: stored.version }),
      })
      if (!isStored(value)) throw new Error('The server returned invalid assistant settings')
      setStored(value)
      setDraft(value.settings)
      setMessage('Assistant settings saved.')
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Unable to save assistant settings')
    } finally {
      submitting.current = false
      setBusy(false)
    }
  }

  const dirty = stored !== null && draft !== null && JSON.stringify(stored.settings) !== JSON.stringify(draft)

  return <section aria-labelledby="admin-assistant-heading">
    <UiStack gap="lg">
      <UiTitle id="admin-assistant-heading" order={1}>AI assistant settings</UiTitle>
      <UiText>Configure the assistant harness. The chat uses the model, system prompt, context, guardrail and skill
        settings; other sections are stored for the harness and do not change chat behavior yet.</UiText>
      {error && <UiAlert role="alert" color="red" title="AI assistant settings">{error}</UiAlert>}
      {message && <UiAlert role="status" color="green" title="Saved">{message}</UiAlert>}
      {!draft && !error && <p role="status">Loading assistant settings...</p>}
      {!draft && error && <UiButton id="admin-assistant-retry" type="button" variant="light" onClick={() => setRetry(n => n + 1)}>Try again</UiButton>}
      {draft && <>
        <UiAccordion id="admin-assistant-sections" defaultValue={['model']}>
          {sections.map(section => <UiAccordionItem key={section.key} value={section.key}
            title={<><strong>{section.title}</strong> <UiText component="span" size="sm">{section.summary}</UiText></>}>
            <UiStack gap="md">
              {section.fields.map(field => {
                const body = section.key === 'skills' ? draft.skills : isRecord(draft[section.key]) ? (draft[section.key] as Json)[field.key] : undefined
                return <SettingsField key={field.key || section.key} id={`assistant-${section.key}-${field.key || 'list'}`}
                  field={field} value={body} onChange={value => set(section.key, field.key, value)} />
              })}
            </UiStack>
          </UiAccordionItem>)}
        </UiAccordion>
        <UiGroup>
          <UiButton id="admin-assistant-save" type="button" disabled={busy || !dirty} onClick={() => void save()}>Save settings</UiButton>
          <UiButton id="admin-assistant-reset" type="button" variant="light" disabled={busy || !dirty}
            onClick={() => { setDraft(stored?.settings ?? null); setMessage('') }}>Discard changes</UiButton>
        </UiGroup>
        {stored && <UiText size="sm">Version {stored.version}, last saved {new Date(stored.updatedAt).toLocaleString()}.</UiText>}
      </>}
    </UiStack>
  </section>
}

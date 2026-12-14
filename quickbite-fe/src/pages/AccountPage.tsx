import { useEffect, useState, type FormEvent } from 'react'
import { useAuth } from 'react-oidc-context'
import { UiAlert, UiButton, UiCard, UiGroup, UiStack, UiText, UiTitle } from '../components/ui'
import { UiTextInput, UiTextarea } from '../components/form-controls'

type Profile = { name: string | null; phone: string | null }
type Address = {
  id: string; contactName: string; phone: string; governorate: string; area: string
  streetAddress: string; building: string; apartment: string | null; instructions: string | null
}

function isProfile(value: unknown): value is Profile {
  if (!value || typeof value !== 'object') return false
  const data = value as Record<string, unknown>
  return ['name', 'phone'].every(key => data[key] === null || typeof data[key] === 'string')
}

function isAddress(value: unknown): value is Address {
  if (!value || typeof value !== 'object') return false
  const data = value as Record<string, unknown>
  return ['id', 'contactName', 'phone', 'governorate', 'area', 'streetAddress', 'building']
    .every(key => typeof data[key] === 'string') &&
    ['apartment', 'instructions'].every(key => data[key] === null || typeof data[key] === 'string')
}

async function request(path: string, token: string, init?: RequestInit): Promise<unknown> {
  const response = await fetch(path, {
    ...init,
    headers: { Authorization: `Bearer ${token}`, ...(init?.body ? { 'Content-Type': 'application/json' } : {}) },
  })
  if (!response.ok) {
    if (response.status === 401) throw new Error('Your session has expired. Sign in again.')
    if (response.status === 403) throw new Error('Your account does not have permission to manage customer details.')
    const body: unknown = await response.json().catch(() => null)
    if (body && typeof body === 'object' && 'detail' in body && typeof body.detail === 'string') throw new Error(body.detail)
    throw new Error(`Account request failed (${response.status}). Please try again.`)
  }
  return response.status === 204 ? null : response.json()
}

export function AccountPage() {
  const auth = useAuth()
  return <AccountView key={auth.user?.profile.sub ?? 'guest'} />
}

function AccountView() {
  const auth = useAuth()
  const token = auth.user?.access_token
  const [profile, setProfile] = useState<Profile | null>(null)
  const [addresses, setAddresses] = useState<Address[]>([])
  const [loading, setLoading] = useState(true)
  const [retry, setRetry] = useState(0)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [editing, setEditing] = useState<Address | 'new' | null>(null)

  useEffect(() => {
    if (!token) return
    const controller = new AbortController()
    Promise.all([
      request('/api/orders/profile', token, { signal: controller.signal }),
      request('/api/orders/addresses', token, { signal: controller.signal }),
    ]).then(([profileValue, addressValue]) => {
      if (!isProfile(profileValue) || !Array.isArray(addressValue) || !addressValue.every(isAddress))
        throw new Error('The server returned invalid account information.')
      setProfile(profileValue)
      setAddresses(addressValue)
      setError(null)
    }).catch((reason: unknown) => {
      if (!controller.signal.aborted) {
        console.error('Unable to load account', reason)
        setError(reason instanceof Error ? reason.message : 'Unable to load account.')
      }
    }).finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [token, retry])

  async function saveProfile(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!token || busy) return
    const data = new FormData(event.currentTarget)
    setBusy(true); setError(null); setMessage(null)
    try {
      const value = await request('/api/orders/profile', token, { method: 'PUT',
        body: JSON.stringify({ name: data.get('name'), phone: data.get('phone') }) })
      if (!isProfile(value)) throw new Error('The server returned an invalid profile.')
      setProfile(value); setMessage('Profile saved.')
    } catch (reason) {
      console.error('Unable to save profile', reason)
      setError(reason instanceof Error ? reason.message : 'Unable to save profile.')
    } finally { setBusy(false) }
  }

  async function saveAddress(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!token || !editing || busy) return
    const data = new FormData(event.currentTarget)
    const fields = ['contactName', 'phone', 'governorate', 'area', 'streetAddress', 'building', 'apartment', 'instructions']
    const payload = Object.fromEntries(fields.map(key => [key, String(data.get(key) ?? '')]))
    setBusy(true); setError(null); setMessage(null)
    try {
      const path = editing === 'new' ? '/api/orders/addresses' : `/api/orders/addresses/${encodeURIComponent(editing.id)}`
      const value = await request(path, token, { method: editing === 'new' ? 'POST' : 'PUT', body: JSON.stringify(payload) })
      if (!isAddress(value)) throw new Error('The server returned an invalid address.')
      setAddresses(current => [value, ...current.filter(item => item.id !== value.id)])
      setEditing(null); setMessage('Address saved.')
    } catch (reason) {
      console.error('Unable to save address', reason)
      setError(reason instanceof Error ? reason.message : 'Unable to save address.')
    } finally { setBusy(false) }
  }

  async function removeAddress(address: Address) {
    if (!token || busy || !window.confirm('Remove this saved address? Past orders will not change.')) return
    setBusy(true); setError(null); setMessage(null)
    try {
      await request(`/api/orders/addresses/${encodeURIComponent(address.id)}`, token, { method: 'DELETE' })
      setAddresses(current => current.filter(item => item.id !== address.id))
      setEditing(null); setMessage('Address removed.')
    } catch (reason) {
      console.error('Unable to remove address', reason)
      setError(reason instanceof Error ? reason.message : 'Unable to remove address.')
    } finally { setBusy(false) }
  }

  if (auth.isLoading) return <p role="status">Checking your sign-in...</p>
  if (auth.error) return <UiAlert color="red" role="alert" title="Sign-in unavailable">{auth.error.message}</UiAlert>
  if (!auth.isAuthenticated) return <UiStack><UiTitle order={1}>Sign in to view your account</UiTitle>
    <UiText>Use the sign-in button above to manage your details.</UiText></UiStack>
  if (loading) return <p role="status">Loading your account...</p>
  if (!profile) return <UiAlert color="red" role="alert" title="Unable to load account">
    {error} <UiButton id="account-retry" type="button" onClick={() => { setLoading(true); setRetry(value => value + 1) }}>Try again</UiButton>
  </UiAlert>
  const address = editing === 'new' ? null : editing
  return <section className="account-page" aria-labelledby="account-heading"><UiStack gap="lg">
    <UiTitle id="account-heading" order={1}>My account</UiTitle>
    {error && <UiAlert color="red" role="alert" title="Unable to save changes">{error}</UiAlert>}
    {message && <UiText role="status">{message}</UiText>}
    <UiText>Email (managed by your sign-in provider): {auth.user?.profile.email || 'Not available'}</UiText>
    <form onSubmit={event => void saveProfile(event)}><UiStack gap="md">
      <UiTitle order={2} size="h3">Profile</UiTitle>
      <UiTextInput id="account-name" name="name" label="Name" defaultValue={profile.name ?? auth.user?.profile.name ?? ''} required maxLength={100} />
      <UiTextInput id="account-phone" name="phone" label="Phone number" type="tel" defaultValue={profile.phone ?? ''} maxLength={25} />
      <UiButton id="account-save-profile" type="submit" disabled={busy}>Save profile</UiButton>
    </UiStack></form>
    <UiTitle order={2} size="h3">Saved addresses</UiTitle>
    <UiText>Changes apply to future orders only. Past order details remain unchanged.</UiText>
    {addresses.length === 0 && <UiText>No saved addresses yet.</UiText>}
    {addresses.map(item => <UiCard key={item.id} component="article" withBorder padding="md"><UiStack gap="sm">
      <UiText>{item.streetAddress}, {item.building}, {item.area}, {item.governorate}</UiText>
      <UiText>{item.contactName} · {item.phone}</UiText>
      <UiGroup><UiButton id={`address-edit-${item.id}`} type="button" disabled={busy}
        onClick={() => { setEditing(item); setError(null); setMessage(null) }}>Edit address</UiButton>
      <UiButton id={`address-delete-${item.id}`} type="button" variant="light" disabled={busy}
        onClick={() => void removeAddress(item)}>Remove address</UiButton></UiGroup>
    </UiStack></UiCard>)}
    <UiButton id="address-add" type="button" disabled={busy} onClick={() => { setEditing('new'); setError(null); setMessage(null) }}>Add address</UiButton>
    {editing && <form key={address?.id ?? 'new'} onSubmit={event => void saveAddress(event)}><UiStack gap="md">
      <UiTitle order={3}>{address ? 'Edit address' : 'New address'}</UiTitle>
      <UiTextInput id="address-name" name="contactName" label="Contact name" defaultValue={address?.contactName ?? profile.name ?? ''} required maxLength={100} />
      <UiTextInput id="address-phone" name="phone" label="Contact phone" type="tel" defaultValue={address?.phone ?? profile.phone ?? ''} required maxLength={25} />
      <UiTextInput id="address-governorate" name="governorate" label="Governorate" defaultValue={address?.governorate} required maxLength={100} />
      <UiTextInput id="address-area" name="area" label="Area or neighborhood" defaultValue={address?.area} required maxLength={100} />
      <UiTextInput id="address-street" name="streetAddress" label="Street address" defaultValue={address?.streetAddress} required maxLength={300} />
      <UiTextInput id="address-building" name="building" label="Building" defaultValue={address?.building} required maxLength={100} />
      <UiTextInput id="address-apartment" name="apartment" label="Apartment (optional)" defaultValue={address?.apartment ?? ''} maxLength={100} />
      <UiTextarea id="address-instructions" name="instructions" label="Delivery instructions (optional)" defaultValue={address?.instructions ?? ''} maxLength={500} />
      <UiGroup><UiButton id="address-save" type="submit" disabled={busy}>Save address</UiButton>
        <UiButton id="address-cancel" type="button" variant="light" disabled={busy} onClick={() => setEditing(null)}>Cancel</UiButton></UiGroup>
    </UiStack></form>}
  </UiStack></section>
}

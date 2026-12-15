import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useAuth } from 'react-oidc-context'
import { hasRealmRole } from '../auth/roles'
import { formatPrice } from '../cart/formatPrice'
import { DeliveryProgress } from '../components/DeliveryProgress'
import { UiTextInput } from '../components/form-controls'
import { UiAlert, UiButton, UiCard, UiGroup, UiSimpleGrid, UiStack, UiText, UiTitle } from '../components/ui'
import { deliveryRequest, isRecord, isTracking, statusLabel, type Tracking } from '../delivery/tracking'

type AdminOrder = {
  id: string; restaurantName: string; sampleData: boolean; status: string
  currency: string; totalMinor: number; createdAt: string; tracking: Tracking
}
type OrderPage = { items: AdminOrder[]; page: number; hasNext: boolean }
type StatusCount = { status: string; count: number }
type Statistics = { realTotal: number; demoTotal: number; real: StatusCount[]; demo: StatusCount[] }
type DashboardState = { orders: OrderPage; statistics: Statistics }

function isOrderPage(value: unknown): value is OrderPage {
  return isRecord(value) && Number.isSafeInteger(value.page) && Number(value.page) >= 0 &&
    typeof value.hasNext === 'boolean' && Array.isArray(value.items) && value.items.every((item: unknown) =>
      isRecord(item) && typeof item.id === 'string' && typeof item.restaurantName === 'string' &&
      typeof item.sampleData === 'boolean' && typeof item.status === 'string' &&
      typeof item.currency === 'string' && /^[A-Z]{3}$/.test(item.currency) &&
      Number.isSafeInteger(item.totalMinor) && Number(item.totalMinor) >= 0 &&
      typeof item.createdAt === 'string' && Number.isFinite(Date.parse(item.createdAt)) &&
      isTracking(item.tracking) && item.tracking.orderId === item.id && item.tracking.sampleData === item.sampleData)
}

function isStatistics(value: unknown): value is Statistics {
  const counts = (data: unknown): data is StatusCount[] => Array.isArray(data) && data.every((item: unknown) =>
    isRecord(item) && typeof item.status === 'string' && Number.isSafeInteger(item.count) && Number(item.count) >= 0)
  return isRecord(value) && Number.isSafeInteger(value.realTotal) && Number(value.realTotal) >= 0 &&
    Number.isSafeInteger(value.demoTotal) && Number(value.demoTotal) >= 0 && counts(value.real) && counts(value.demo)
}

export default function AdminOrdersPage() {
  const auth = useAuth()
  const token = auth.user?.access_token
  if (auth.isLoading) return <p role="status">Checking administrator access...</p>
  if (auth.error) return <UiAlert role="alert" color="red" title="Sign-in unavailable">{auth.error.message}</UiAlert>
  if (!auth.isAuthenticated || !token || !hasRealmRole(token, 'ADMIN')) {
    return <UiStack><UiTitle order={1}>Administrator access required</UiTitle>
      <UiText>Sign in with an account assigned the ADMIN realm role to manage deliveries.</UiText></UiStack>
  }
  return <AdminDashboard key={auth.user?.profile.sub} token={token} />
}

function AdminDashboard({ token }: { token: string }) {
  const [page, setPage] = useState(0)
  const [retry, setRetry] = useState(0)
  const [data, setData] = useState<DashboardState | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const manageButton = useRef<HTMLButtonElement | null>(null)

  useEffect(() => {
    const controller = new AbortController()
    Promise.all([
      deliveryRequest(`/api/admin/orders?page=${page}`, token, { signal: controller.signal }),
      deliveryRequest('/api/admin/orders/statistics', token, { signal: controller.signal }),
    ]).then(([orders, statistics]) => {
      if (!isOrderPage(orders) || orders.page !== page || !isStatistics(statistics)) {
        throw new Error('The server returned invalid dashboard data')
      }
      if (controller.signal.aborted) return
      setData({ orders, statistics })
      setError(null)
    }).catch((reason: unknown) => {
      if (controller.signal.aborted) return
      console.error('Unable to load administrator orders', reason)
      setError(reason instanceof Error ? reason.message : 'Unable to load administrator orders')
    }).finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [token, page, retry])

  function refresh() {
    setLoading(true)
    setRetry(value => value + 1)
  }

  return <section className="admin-orders" aria-labelledby="admin-orders-heading">
    <UiStack gap="lg">
      <UiTitle id="admin-orders-heading" order={1}>Admin dashboard</UiTitle>
      <UiText>Manage delivery progress. Manual driver locations are available only for demo orders.
        Real status changes record administrator actions; restaurant and driver integrations are not connected.</UiText>
      <UiButton id="admin-orders-refresh" type="button" variant="light" disabled={loading} onClick={refresh}>
        Refresh orders and statistics
      </UiButton>
      {loading && <p role="status">Loading dashboard...</p>}
      {error && <UiAlert role="alert" color="red" title="Unable to refresh dashboard">
        {error} {data && 'Previously loaded statistics may be out of date.'}
      </UiAlert>}
      {data && <>
        <UiSimpleGrid cols={{ base: 1, sm: 2 }}>
          {(['real', 'demo'] as const).map(kind => <UiCard key={kind} withBorder padding="md">
            <UiTitle order={2} size="h3">
              {kind === 'real' ? `Real orders (${data.statistics.realTotal})` : `Demo orders (${data.statistics.demoTotal})`}
            </UiTitle>
            {kind === 'demo' && <UiText size="sm">Simulations only; excluded from real order counts.</UiText>}
            {data.statistics[kind].length === 0 ? <UiText>No orders yet.</UiText> :
              <dl className="order-statistics">{data.statistics[kind].map(item => <div key={item.status}>
                <dt>{statusLabel(item.status)}</dt><dd>{item.count}</dd>
              </div>)}</dl>}
          </UiCard>)}
        </UiSimpleGrid>
        <UiTitle order={2} size="h3">Orders</UiTitle>
        {data.orders.items.length === 0 && <UiText>No orders on this page.</UiText>}
        <UiSimpleGrid cols={{ base: 1, sm: 2 }} spacing="md">
          {data.orders.items.map(order => <UiCard key={order.id} component="article" withBorder padding="md">
            <UiStack gap="sm">
              <UiTitle order={3} size="h4">{order.restaurantName}</UiTitle>
              <UiText size="sm">Reference: {order.id}</UiText>
              <UiText fw={600}>{order.sampleData ? 'Demo order' : 'Real order'} · {statusLabel(order.tracking.status)}</UiText>
              <UiText>{formatPrice(order.totalMinor, order.currency)}</UiText>
              <UiText size="sm">{new Date(order.createdAt).toLocaleString()}</UiText>
              <UiButton id={`admin-manage-${order.id}`} type="button" variant="light"
                onClick={event => { manageButton.current = event.currentTarget; setSelectedId(order.id) }}>Manage delivery</UiButton>
            </UiStack>
          </UiCard>)}
        </UiSimpleGrid>
        <UiGroup>
          <UiButton id="admin-orders-previous" type="button" disabled={loading || page === 0} onClick={() => {
            setLoading(true); setData(null); setPage(value => value - 1)
          }}>Previous</UiButton>
          <UiText>Page {page + 1}</UiText>
          <UiButton id="admin-orders-next" type="button" disabled={loading || !data.orders.hasNext} onClick={() => {
            setLoading(true); setData(null); setPage(value => value + 1)
          }}>Next</UiButton>
        </UiGroup>
      </>}
      {selectedId && <AdminDeliveryEditor key={selectedId} orderId={selectedId} token={token}
        onSaved={refresh} onClose={() => { setSelectedId(null); manageButton.current?.focus() }} />}
    </UiStack>
  </section>
}

function AdminDeliveryEditor({ orderId, token, onSaved, onClose }: {
  orderId: string; token: string; onSaved: () => void; onClose: () => void
}) {
  const [tracking, setTracking] = useState<Tracking | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)
  const [retry, setRetry] = useState(0)
  const submitting = useRef(false)
  const activeRequest = useRef<AbortController | null>(null)
  const editorRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    editorRef.current?.focus()
    return () => activeRequest.current?.abort()
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    deliveryRequest(`/api/admin/orders/${encodeURIComponent(orderId)}/tracking`, token, { signal: controller.signal })
      .then(value => {
        if (!isTracking(value) || value.orderId !== orderId) throw new Error('The server returned invalid delivery tracking')
        if (controller.signal.aborted) return
        setTracking(value)
        setError(null)
      }).catch((reason: unknown) => {
        if (controller.signal.aborted) return
        console.error('Unable to load administrator delivery', reason)
        setError(reason instanceof Error ? reason.message : 'Unable to load delivery')
      }).finally(() => { if (!controller.signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [orderId, token, retry])

  async function update(action: 'status' | 'driver' | 'location', body: Record<string, unknown>) {
    if (!tracking || submitting.current || loading) return
    submitting.current = true
    setBusy(true)
    setMessage('')
    setError(null)
    const controller = new AbortController()
    activeRequest.current = controller
    try {
      const value = await deliveryRequest(`/api/admin/orders/${encodeURIComponent(orderId)}/${action}`, token, {
        method: 'PUT', signal: controller.signal, body: JSON.stringify({ ...body, expectedVersion: tracking.version }),
      })
      if (!isTracking(value) || value.orderId !== orderId) throw new Error('The server returned invalid delivery tracking')
      if (controller.signal.aborted) return
      setTracking(value)
      setMessage('Delivery updated.')
      onSaved()
    } catch (reason) {
      if (controller.signal.aborted) return
      console.error('Unable to update delivery', reason)
      setError(reason instanceof Error ? reason.message : 'Unable to update delivery')
    } finally {
      submitting.current = false
      if (!controller.signal.aborted) setBusy(false)
    }
  }

  function saveForm(event: FormEvent<HTMLFormElement>, action: 'driver' | 'location') {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    void update(action, action === 'driver' ? { driverName: String(data.get('driverName') ?? '') }
      : { latitude: Number(data.get('latitude')), longitude: Number(data.get('longitude')) })
  }

  const active = tracking !== null && tracking.status !== null && tracking.status !== 'DELIVERED'
  return <div ref={editorRef} tabIndex={-1} className="admin-delivery-editor" aria-labelledby="admin-delivery-heading">
    <UiStack gap="md">
      <UiTitle id="admin-delivery-heading" order={2}>Manage delivery</UiTitle>
      <UiText>Order reference: {orderId}</UiText>
      <UiGroup>
        <UiButton id="admin-delivery-refresh" type="button" variant="light" disabled={busy || loading} onClick={() => {
          setLoading(true); setMessage(''); setRetry(value => value + 1)
        }}>Refresh delivery</UiButton>
        <UiButton id="admin-delivery-close" type="button" variant="subtle" disabled={busy} onClick={onClose}>Close delivery</UiButton>
      </UiGroup>
      {loading && <p role="status">Loading delivery...</p>}
      {error && <UiAlert role="alert" color="red" title="Delivery could not be updated">
        {error} Refresh delivery to load the latest state before retrying.
      </UiAlert>}
      <div role="status">{message}</div>
      {tracking && <>
        <DeliveryProgress id="admin-tracking" tracking={tracking} />
        <UiButton id="admin-delivery-advance" type="button" disabled={busy || loading || tracking.nextStatus === null}
          loading={busy} onClick={() => void update('status', { status: tracking.nextStatus })}>
          {tracking.status === null ? 'Start simulation' : tracking.nextStatus
            ? `Mark ${statusLabel(tracking.nextStatus).toLowerCase()}` : 'Delivery complete'}
        </UiButton>
        {active && tracking.status !== 'OUT_FOR_DELIVERY' && <form key={`driver-${tracking.version}`} onSubmit={event => saveForm(event, 'driver')}>
          <fieldset disabled={busy || loading} className="checkout-fields">
            <legend>{tracking.sampleData ? 'Demo driver assignment' : 'Driver assignment'}</legend>
            <UiStack gap="md">
              <UiTextInput id="admin-driver-name" name="driverName" label="Driver name" required maxLength={100}
                defaultValue={tracking.driverName ?? ''} />
              <UiButton id="admin-driver-save" type="submit">Save driver</UiButton>
            </UiStack>
          </fieldset>
        </form>}
        {tracking.sampleData && active && <form key={`location-${tracking.version}`} onSubmit={event => saveForm(event, 'location')}>
          <fieldset disabled={busy || loading || tracking.driverName === null} className="checkout-fields">
            <legend>Demo location testing</legend>
            <UiStack gap="md">
              <UiText>Enter test coordinates to update this customer's simulated driver marker. Assign a demo driver first.</UiText>
              <UiTextInput id="admin-driver-latitude" name="latitude" label="Latitude" type="number" min={-90} max={90}
                step="any" required defaultValue={tracking.location?.latitude} />
              <UiTextInput id="admin-driver-longitude" name="longitude" label="Longitude" type="number" min={-180} max={180}
                step="any" required defaultValue={tracking.location?.longitude} />
              <UiButton id="admin-location-save" type="submit">Update demo location</UiButton>
            </UiStack>
          </fieldset>
        </form>}
      </>}
    </UiStack>
  </div>
}

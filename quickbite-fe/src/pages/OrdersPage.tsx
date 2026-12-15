import { useEffect, useState } from 'react'
import { useAuth } from 'react-oidc-context'
import { Link } from 'react-router-dom'
import { UiAlert, UiBadge, UiButton, UiCard, UiGroup, UiStack, UiText, UiTitle } from '../components/ui'
import { formatPrice } from '../cart/formatPrice'
import { orderStatusLabel } from '../delivery/tracking'

const dateFormat = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })

type Summary = {
  id: string; restaurantName: string; sampleData: boolean; status: string
  currency: string; totalMinor: number; createdAt: string
}
type OrderPage = { items: Summary[]; page: number; hasNext: boolean }
type State = { status: 'loading' } | { status: 'error'; message: string } | { status: 'loaded'; data: OrderPage }

function isOrderPage(value: unknown): value is OrderPage {
  if (typeof value !== 'object' || value === null) return false
  const data = value as Record<string, unknown>
  return Number.isSafeInteger(data.page) && typeof data.hasNext === 'boolean' &&
    Array.isArray(data.items) && data.items.every((item: unknown) => {
      if (typeof item !== 'object' || item === null) return false
      const order = item as Record<string, unknown>
      return ['id', 'restaurantName', 'status', 'currency', 'createdAt'].every(key => typeof order[key] === 'string') &&
        typeof order.sampleData === 'boolean' && Number.isSafeInteger(order.totalMinor) && Number(order.totalMinor) >= 0
    })
}

export function OrdersPage() {
  const auth = useAuth()
  return <CustomerOrders key={auth.user?.profile.sub ?? 'guest'} />
}

function CustomerOrders() {
  const auth = useAuth()
  const [page, setPage] = useState(0)
  const [retry, setRetry] = useState(0)
  const [state, setState] = useState<State>({ status: 'loading' })

  useEffect(() => {
    if (!auth.user?.access_token) return
    const controller = new AbortController()
    fetch(`/api/orders?page=${page}`, {
      headers: { Authorization: `Bearer ${auth.user.access_token}` }, signal: controller.signal,
    }).then(async response => {
      if (!response.ok) throw new Error(`Unable to load orders (${response.status})`)
      const value: unknown = await response.json()
      if (!isOrderPage(value) || value.page !== page) throw new Error('The server returned an invalid order list')
      setState({ status: 'loaded', data: value })
    }).catch((reason: unknown) => {
      if (controller.signal.aborted) return
      console.error('Unable to load orders', reason)
      setState({ status: 'error', message: reason instanceof Error ? reason.message : 'Unable to load orders' })
    })
    return () => controller.abort()
  }, [auth.user?.access_token, page, retry])

  if (auth.isLoading) return <p role="status">Checking your sign-in...</p>
  if (auth.error) return <UiAlert color="red" role="alert" title="Sign-in unavailable">{auth.error.message}</UiAlert>
  if (!auth.isAuthenticated) return <UiStack><UiTitle order={1}>Sign in to view your orders</UiTitle>
    <UiText>Use the sign-in button above to view your private order history.</UiText></UiStack>
  return <section aria-labelledby="orders-heading"><UiStack gap="md">
    <UiTitle id="orders-heading" order={1}>My orders</UiTitle>
    {state.status === 'loading' && <p role="status">Loading orders...</p>}
    {state.status === 'error' && <UiAlert color="red" role="alert" title="Unable to load orders">
      {state.message} <UiButton id="orders-retry" type="button" onClick={() => {
        setState({ status: 'loading' }); setRetry(value => value + 1)
      }}>Try again</UiButton>
    </UiAlert>}
    {state.status === 'loaded' && <>
      {state.data.items.length === 0 && <UiText>No orders on this page.</UiText>}
      {state.data.items.map(order => <UiCard key={order.id} component="article" withBorder padding="md" className="order-card">
        <UiGroup justify="space-between" align="flex-start" gap="xs">
          <UiTitle order={2} size="h4">
            <Link to={`/orders/${encodeURIComponent(order.id)}`}>{order.restaurantName}<span className="visually-hidden">, order {order.id}</span></Link>
          </UiTitle>
          {order.sampleData && <UiBadge variant="light">Demo order</UiBadge>}
        </UiGroup>
        <UiText size="sm">Status: {orderStatusLabel(order.status)}</UiText>
        <UiText size="sm" c="dimmed">
          <time dateTime={order.createdAt}>{dateFormat.format(new Date(order.createdAt))}</time> · Ref. {order.id}
        </UiText>
        <UiText fw={700}>{formatPrice(order.totalMinor, order.currency)}</UiText>
      </UiCard>)}
      {(page > 0 || state.data.hasNext) && <UiGroup>
        <UiButton id="orders-previous" type="button" variant="light" disabled={page === 0} onClick={() => {
          setState({ status: 'loading' }); setPage(value => value - 1)
        }}>Previous</UiButton>
        <UiText>Page {page + 1}</UiText>
        <UiButton id="orders-next" type="button" variant="light" disabled={!state.data.hasNext} onClick={() => {
          setState({ status: 'loading' }); setPage(value => value + 1)
        }}>Next</UiButton>
      </UiGroup>}
    </>}
  </UiStack></section>
}

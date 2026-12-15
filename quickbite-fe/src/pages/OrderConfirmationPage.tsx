import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useAuth } from 'react-oidc-context'
import { UiAlert, UiButton, UiCard, UiGroup, UiStack, UiText, UiTitle } from '../components/ui'
import { formatPrice } from '../cart/formatPrice'
import { orderStatusLabel } from '../delivery/tracking'
import { CustomerDeliveryTracking } from '../components/CustomerDeliveryTracking'

type OrderDetails = {
  id: string
  restaurantName: string
  sampleData: boolean
  status: string
  paymentMethod: string
  currency: string
  items: Array<{ name: string; quantity: number; lineTotalMinor: number }>
  totalMinor: number
}

function isOrder(value: unknown): value is OrderDetails {
  if (typeof value !== 'object' || value === null) return false
  const data = value as Record<string, unknown>
  return typeof data.id === 'string' && typeof data.restaurantName === 'string' &&
    typeof data.sampleData === 'boolean' && typeof data.status === 'string' &&
    typeof data.paymentMethod === 'string' && typeof data.currency === 'string' &&
    Number.isSafeInteger(data.totalMinor) && Array.isArray(data.items)
}

export function OrderConfirmationPage() {
  const { id = '' } = useParams()
  const auth = useAuth()
  return <OrderDetailsView key={`${auth.user?.profile.sub ?? 'guest'}:${id}`} id={id} />
}

function OrderDetailsView({ id }: { id: string }) {
  const auth = useAuth()
  const [order, setOrder] = useState<OrderDetails | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!auth.user?.access_token || !id) return
    const controller = new AbortController()
    fetch(`/api/orders/${encodeURIComponent(id)}`, {
      headers: { Authorization: `Bearer ${auth.user.access_token}` },
      signal: controller.signal,
    }).then(async response => {
      if (!response.ok) throw new Error(`Unable to load order (${response.status})`)
      const value: unknown = await response.json()
      if (!isOrder(value) || value.id !== id) throw new Error('The server returned an invalid order')
      setOrder(value)
    }).catch((reason: unknown) => {
      if (controller.signal.aborted) return
      console.error('Unable to load order details', reason)
      setError(reason instanceof Error ? reason.message : 'Unable to load order details')
    })
    return () => controller.abort()
  }, [auth.user?.access_token, id])

  if (auth.isLoading) return <p role="status">Loading order...</p>
  if (!auth.isAuthenticated) {
    return <UiStack><UiTitle order={1}>Sign in to view your order</UiTitle>
      <UiText>Order details are private to the customer who placed the order.</UiText>
      <button type="button" className="sign-in-link" onClick={() => {
        sessionStorage.setItem('quickbite.oidc-return-to', window.location.pathname)
        void auth.signinRedirect().catch((reason: unknown) => {
          console.error('Unable to start sign-in', reason)
          setError(reason instanceof Error ? reason.message : 'Unable to start sign-in')
        })
      }}>Sign in with QuickBite</button>
      {error && <UiAlert color="red" role="alert" title="Sign-in unavailable">{error}</UiAlert>}
    </UiStack>
  }
  if (error) return <UiAlert color="red" role="alert" title="Unable to load order">{error}</UiAlert>
  if (!order) return <p role="status">Loading order...</p>

  return (
    <section aria-labelledby="order-heading">
      <UiStack gap="md">
        <UiTitle id="order-heading" order={1}>{order.sampleData ? 'Demo order' : 'Order received'}</UiTitle>
        {order.sampleData ? (
          <UiAlert color="blue" title="Demo only">
            This sample order was saved as a demo. It was not sent to a restaurant and will not be prepared or delivered.
          </UiAlert>
        ) : null}
        <UiCard withBorder padding="md" className="order-summary-card">
          <UiStack gap={4}>
            <UiText>Order reference: <strong>{order.id}</strong></UiText>
            <UiText>Restaurant: <strong>{order.restaurantName}</strong></UiText>
            {order.sampleData && <UiText>Status: <strong>{orderStatusLabel(order.status)}</strong></UiText>}
            <UiText>Payment: <strong>Cash on delivery</strong></UiText>
          </UiStack>
        </UiCard>
        {auth.user?.access_token && <CustomerDeliveryTracking id="order-tracking" orderId={id} token={auth.user.access_token} />}
        <UiCard component="section" withBorder padding="md" aria-labelledby="order-items-heading">
          <UiStack gap="xs">
            <UiTitle id="order-items-heading" order={2} size="h4">Items</UiTitle>
            <ul className="order-items">
              {order.items.map((item, index) => (
                <li key={`${item.name}-${index}`}>
                  <span>{item.quantity} × {item.name}</span>
                  <span>{formatPrice(item.lineTotalMinor, order.currency)}</span>
                </li>
              ))}
            </ul>
            <UiGroup justify="space-between" className="order-total">
              <UiText fw={700}>Total</UiText>
              <UiText fw={700}>{formatPrice(order.totalMinor, order.currency)}</UiText>
            </UiGroup>
          </UiStack>
        </UiCard>
        <UiGroup>
          <UiButton id="order-my-orders" component={Link} to="/orders" variant="light">My orders</UiButton>
          <UiButton id="order-browse" component={Link} to="/restaurants" variant="subtle">Browse more restaurants</UiButton>
        </UiGroup>
      </UiStack>
    </section>
  )
}

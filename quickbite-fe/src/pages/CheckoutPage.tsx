import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useAuth } from 'react-oidc-context'
import { Link, useNavigate } from 'react-router-dom'
import { UiAlert, UiButton, UiStack, UiText, UiTitle } from '../components/ui'
import { UiNativeSelect, UiTextInput, UiTextarea } from '../components/form-controls'
import { useCart } from '../cart/CartContext'
import { formatPrice } from '../cart/formatPrice'

type DeliveryAddress = {
  contactName: string
  phone: string
  governorate: string
  area: string
  streetAddress: string
  building: string
  apartment: string | null
  instructions: string | null
}

function isAddress(value: unknown): value is DeliveryAddress {
  if (typeof value !== 'object' || value === null) return false
  const address = value as Record<string, unknown>
  return ['contactName', 'phone', 'governorate', 'area', 'streetAddress', 'building']
    .every(key => typeof address[key] === 'string') &&
    ['apartment', 'instructions'].every(key => address[key] === null || typeof address[key] === 'string')
}

type OrderLine = {
  menuItemId: string
  name: string
  quantity: number
  unitPriceMinor: number
  lineTotalMinor: number
  currency: string
}

type Quote = {
  restaurantId: string
  restaurantName: string
  sampleData: boolean
  currency: string
  items: OrderLine[]
  subtotalMinor: number
  deliveryFeeMinor: number
  taxBasisPoints: number
  taxMinor: number
  totalMinor: number
}

function isQuote(value: unknown): value is Quote {
  if (typeof value !== 'object' || value === null) return false
  const data = value as Record<string, unknown>
  return typeof data.restaurantId === 'string' && typeof data.restaurantName === 'string' &&
    typeof data.sampleData === 'boolean' && typeof data.currency === 'string' &&
    Array.isArray(data.items) && ['subtotalMinor', 'deliveryFeeMinor', 'taxMinor', 'totalMinor']
      .every(key => Number.isSafeInteger(data[key]) && Number(data[key]) >= 0) &&
    Number.isInteger(data.taxBasisPoints) && Number(data.taxBasisPoints) >= 0 &&
    Number(data.taxBasisPoints) <= 10000
}

async function responseError(response: Response) {
  if (response.status === 401) return 'Your session has expired. Sign in again and retry.'
  if (response.status === 403) return 'Your account does not have permission to place orders. Contact an administrator.'
  const body: unknown = await response.json().catch(() => null)
  if (typeof body === 'object' && body !== null && 'detail' in body && typeof body.detail === 'string') {
    return body.detail
  }
  if (response.status >= 500) return 'The order service is unavailable. Please try again.'
  return `Unable to process the order (${response.status}). Please check your details and retry.`
}

export function CheckoutPage() {
  const auth = useAuth()
  return <CheckoutForm key={auth.user?.profile.sub ?? 'guest'} />
}

function CheckoutForm() {
  const auth = useAuth()
  const navigate = useNavigate()
  const { cart, clearCart } = useCart()
  const [quote, setQuote] = useState<Quote | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const idempotencyKey = useRef<string | null>(null)
  const [addresses, setAddresses] = useState<DeliveryAddress[]>([])
  const [addressError, setAddressError] = useState<string | null>(null)
  const [selectedAddress, setSelectedAddress] = useState('')
  const [addressRetry, setAddressRetry] = useState(0)

  useEffect(() => {
    if (!auth.user?.access_token) return
    const controller = new AbortController()
    fetch('/api/orders/addresses', {
      headers: { Authorization: `Bearer ${auth.user.access_token}` }, signal: controller.signal,
    }).then(async response => {
      if (!response.ok) throw new Error(`Unable to load saved addresses (${response.status})`)
      const data: unknown = await response.json()
      if (!Array.isArray(data) || !data.every(isAddress)) throw new Error('Invalid saved addresses')
      setAddresses(data)
      setAddressError(null)
    }).catch((reason: unknown) => {
      if (controller.signal.aborted) return
      console.error('Unable to load saved addresses', reason)
      setAddressError('Unable to load saved addresses. You can still enter an address manually.')
    })
    return () => controller.abort()
  }, [auth.user?.access_token, addressRetry])

  async function signIn() {
    try {
      sessionStorage.setItem('quickbite.oidc-return-to', window.location.pathname)
      await auth.signinRedirect()
    } catch (reason) {
      console.error('Unable to start sign-in', reason)
      setError(reason instanceof Error ? reason.message : 'Unable to start sign-in')
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!cart || !auth.user?.access_token) return
    const formData = new FormData(event.currentTarget)
    const address: DeliveryAddress = {
      contactName: String(formData.get('contactName') ?? ''),
      phone: String(formData.get('phone') ?? ''),
      governorate: String(formData.get('governorate') ?? ''),
      area: String(formData.get('area') ?? ''),
      streetAddress: String(formData.get('streetAddress') ?? ''),
      building: String(formData.get('building') ?? ''),
      apartment: String(formData.get('apartment') ?? ''),
      instructions: String(formData.get('instructions') ?? ''),
    }
    const payload = {
      restaurantId: cart.restaurantId,
      items: cart.items.map(item => ({ menuItemId: item.id, quantity: item.quantity })),
      address,
      paymentMethod: 'CASH_ON_DELIVERY',
    }
    setBusy(true)
    setError(null)
    try {
      if (!quote) {
        const response = await fetch('/api/orders/quote', {
          method: 'POST',
          headers: { Authorization: `Bearer ${auth.user.access_token}`, 'Content-Type': 'application/json' },
          body: JSON.stringify(payload),
        })
        if (!response.ok) throw new Error(await responseError(response))
        const data: unknown = await response.json()
        if (!isQuote(data)) throw new Error('The server returned an invalid order quote')
        setQuote(data)
        return
      }

      idempotencyKey.current ??= crypto.randomUUID()
      const response = await fetch('/api/orders', {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${auth.user.access_token}`,
          'Content-Type': 'application/json',
          'Idempotency-Key': idempotencyKey.current,
        },
        body: JSON.stringify({ ...payload, expectedTotalMinor: quote.totalMinor }),
      })
      if (!response.ok) {
        const message = await responseError(response)
        if (response.status === 409) {
          setQuote(null)
          idempotencyKey.current = null
        }
        throw new Error(message)
      }
      const order: unknown = await response.json()
      if (typeof order !== 'object' || order === null || !('id' in order) || typeof order.id !== 'string') {
        throw new Error('The server returned an invalid order')
      }
      clearCart()
      navigate(`/orders/${encodeURIComponent(order.id)}`)
    } catch (reason) {
      console.error('Unable to complete checkout', reason)
      setError(reason instanceof Error ? reason.message : 'Unable to complete checkout')
    } finally {
      setBusy(false)
    }
  }

  if (auth.isLoading) return <p role="status">Checking your sign-in...</p>
  if (auth.error) return <UiAlert color="red" role="alert" title="Sign-in unavailable">{auth.error.message}</UiAlert>
  if (!auth.isAuthenticated) {
    return (
      <UiStack gap="md">
        <UiTitle order={1}>Sign in to checkout</UiTitle>
        <UiText>Your guest cart stays on this device. Sign in with a QuickBite customer account to continue.</UiText>
        <UiButton id="checkout-sign-in" type="button" onClick={() => void signIn()}>Sign in with QuickBite</UiButton>
      </UiStack>
    )
  }
  if (!cart) {
    return <UiStack align="flex-start"><UiTitle order={1}>Your cart is empty</UiTitle>
      <UiButton id="checkout-browse" component={Link} to="/restaurants" size="md" className="cta-button">Browse restaurants</UiButton></UiStack>
  }

  const selected = selectedAddress === '' ? undefined : addresses[Number(selectedAddress)]
  return (
    <section aria-labelledby="checkout-heading">
      <UiStack gap="lg">
        <UiTitle id="checkout-heading" order={1}>Delivery and payment</UiTitle>
        {cart.sampleData && (
          <UiAlert color="blue" title="Sample order">
            This restaurant and its menu are sample data. Orders are demos only and are not sent to a restaurant or fulfilled.
          </UiAlert>
        )}
        {error && <UiAlert color="red" role="alert" title="Checkout could not continue">{error}</UiAlert>}
        {addressError && <UiAlert color="red" role="alert" title="Saved addresses unavailable">
          {addressError} <UiButton id="checkout-address-retry" type="button" onClick={() => setAddressRetry(value => value + 1)}>Try again</UiButton>
        </UiAlert>}
        <form onSubmit={event => void submit(event)} onInput={() => {
          if (quote) setQuote(null)
          idempotencyKey.current = null
        }}>
          <fieldset disabled={busy} className="checkout-fields">
            <legend>Delivery address and payment</legend>
            <UiStack gap="md">
            {addresses.length > 0 && <UiNativeSelect id="checkout-saved-address" label="Saved delivery address"
              value={selectedAddress} data={[{ value: '', label: 'Enter a new address' },
                ...addresses.map((address, index) => ({ value: String(index),
                  label: `${address.streetAddress}, ${address.building}, ${address.area}` }))]}
              onChange={event => { setSelectedAddress(event.currentTarget.value); setQuote(null); idempotencyKey.current = null }} />}
            <UiText size="sm">Addresses used for placed orders are saved to your account. <Link to="/account">Manage addresses</Link></UiText>
            <UiStack key={selectedAddress} gap="md">
            <div className="form-pair">
            <UiTextInput id="checkout-contact-name" name="contactName" label="Contact name" defaultValue={selected?.contactName} required maxLength={100} />
            <UiTextInput id="checkout-phone" name="phone" label="Phone number" type="tel" autoComplete="tel" defaultValue={selected?.phone} required maxLength={25} />
            </div>
            <div className="form-pair">
            <UiTextInput id="checkout-governorate" name="governorate" label="Governorate" defaultValue={selected?.governorate} required maxLength={100} />
            <UiTextInput id="checkout-area" name="area" label="Area or neighborhood" defaultValue={selected?.area} required maxLength={100} />
            </div>
            <UiTextInput id="checkout-street" name="streetAddress" label="Street address" defaultValue={selected?.streetAddress} required maxLength={300} />
            <div className="form-pair">
            <UiTextInput id="checkout-building" name="building" label="Building" defaultValue={selected?.building} required maxLength={100} />
            <UiTextInput id="checkout-apartment" name="apartment" label="Apartment (optional)" defaultValue={selected?.apartment ?? ''} maxLength={100} />
            </div>
            <UiTextarea id="checkout-instructions" name="instructions" label="Delivery instructions (optional)" defaultValue={selected?.instructions ?? ''} maxLength={500} />
            </UiStack>
            <fieldset className="payment-choice">
              <legend>Payment method</legend>
              <label><input type="radio" name="paymentMethod" value="CASH_ON_DELIVERY" checked readOnly /> Cash on delivery</label>
              <label><input type="radio" name="disabled-payment" disabled /> Paymob (not available yet)</label>
            </fieldset>
            {quote && (
              <section aria-labelledby="quote-heading" className="checkout-quote">
                <UiTitle id="quote-heading" order={2} size="h4">Order total</UiTitle>
                <dl className="order-statistics">
                  <div><dt>Items</dt><dd>{formatPrice(quote.subtotalMinor, quote.currency)}</dd></div>
                  <div><dt>Delivery</dt><dd>{formatPrice(quote.deliveryFeeMinor, quote.currency)}</dd></div>
                  <div><dt>Tax</dt><dd>{formatPrice(quote.taxMinor, quote.currency)}</dd></div>
                </dl>
                <UiText fw={700} size="lg">Total: {formatPrice(quote.totalMinor, quote.currency)}</UiText>
                {quote.sampleData && <UiText c="dimmed">These totals are illustrative for this demo order.</UiText>}
              </section>
            )}
            <UiButton id="checkout-submit" type="submit" size="md" className="cart-checkout-button" disabled={busy}>
              {busy ? 'Please wait...' : quote ? 'Place order' : 'Review order'}
            </UiButton>
            </UiStack>
          </fieldset>
        </form>
      </UiStack>
    </section>
  )
}

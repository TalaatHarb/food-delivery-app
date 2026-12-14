import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { RestaurantMenu, type MenuItem } from '../components/RestaurantMenu'
import { UiImage } from '../components/UiImage'
import { UiAlert, UiButton, UiStack, UiText, UiTitle } from '../components/ui'

type RestaurantDetails = {
  id: string; name: string; cuisine: string; location: string; logoUrl: string | null
  description: string | null; openingHours: string | null
  deliveryMinutesMin: number | null; deliveryMinutesMax: number | null
  sampleData: boolean; orderingEnabled: boolean; menu: MenuItem[]
}
type LoadState =
  | { id: string; status: 'loading' }
  | { id: string; status: 'error' }
  | { id: string; status: 'not-found' }
  | { id: string; status: 'loaded'; data: RestaurantDetails }

const isNullableString = (value: unknown) => value === null || typeof value === 'string'

function isRestaurantDetails(value: unknown): value is RestaurantDetails {
  if (typeof value !== 'object' || value === null) return false
  const data = value as Record<string, unknown>
  const validTime = (time: unknown) => time === null || (Number.isSafeInteger(time) && Number(time) >= 0)
  return ['id', 'name', 'cuisine', 'location'].every(key => typeof data[key] === 'string') &&
    ['logoUrl', 'description', 'openingHours'].every(key => isNullableString(data[key])) &&
    validTime(data.deliveryMinutesMin) && validTime(data.deliveryMinutesMax) &&
    ((data.deliveryMinutesMin === null && data.deliveryMinutesMax === null) ||
      (typeof data.deliveryMinutesMin === 'number' && typeof data.deliveryMinutesMax === 'number' &&
        data.deliveryMinutesMin <= data.deliveryMinutesMax)) &&
    typeof data.sampleData === 'boolean' && typeof data.orderingEnabled === 'boolean' &&
    Array.isArray(data.menu) && data.menu.every((value: unknown) => {
      if (typeof value !== 'object' || value === null) return false
      const item = value as Record<string, unknown>
      return ['id', 'name', 'category'].every(key => typeof item[key] === 'string') &&
        isNullableString(item.description) && isNullableString(item.imageUrl) &&
        Number.isSafeInteger(item.priceMinor) && Number(item.priceMinor) >= 0 &&
        typeof item.currency === 'string' && /^[A-Z]{3}$/.test(item.currency)
    })
}

export function RestaurantPage() {
  const { id = '' } = useParams()
  const [retry, setRetry] = useState(0)
  const [state, setState] = useState<LoadState>({ id, status: 'loading' })

  useEffect(() => {
    const controller = new AbortController()
    fetch(`/api/restaurants/${encodeURIComponent(id)}`, { signal: controller.signal })
      .then(async response => {
        if (response.status === 404) {
          setState({ id, status: 'not-found' })
          return
        }
        if (!response.ok) throw new Error(`Restaurant request failed: ${response.status}`)
        const data: unknown = await response.json()
        if (!isRestaurantDetails(data) || data.id !== id) throw new Error('Invalid restaurant response')
        setState({ id, status: 'loaded', data })
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        console.error('Unable to load restaurant', error)
        setState({ id, status: 'error' })
      })
    return () => controller.abort()
  }, [id, retry])

  if (state.id !== id || state.status === 'loading') return <p role="status">Loading restaurant...</p>
  if (state.status === 'not-found') return (
    <UiStack><UiTitle order={1}>Restaurant not found</UiTitle><Link to="/restaurants">Browse restaurants</Link></UiStack>
  )
  if (state.status === 'error') return (
    <UiAlert color="red" role="alert" title="Unable to load restaurant">
      <UiText>Check your connection and try again.</UiText>
      <UiButton id="restaurant-details-retry" type="button" mt="sm" onClick={() => {
        setState({ id, status: 'loading' })
        setRetry(value => value + 1)
      }}>Try again</UiButton>
    </UiAlert>
  )

  const restaurant = state.data
  return (
    <div className="restaurant-details">
      <UiStack gap="lg">
        <Link to="/restaurants">Back to restaurants</Link>
        {restaurant.sampleData && (
          <UiAlert color="blue" title="Sample data">
            Menu items, prices, opening hours and delivery estimates are illustrative, not verified restaurant information.
          </UiAlert>
        )}
        <header className="restaurant-details-header">
          <UiImage id="restaurant-logo" src={restaurant.logoUrl} kind="restaurant" />
          <div>
            <UiTitle order={1}>{restaurant.name}</UiTitle>
            <UiText>{restaurant.cuisine}</UiText>
            <UiText c="dimmed">{restaurant.location}</UiText>
            {restaurant.description && <UiText mt="sm">{restaurant.description}</UiText>}
          </div>
        </header>
        {(restaurant.openingHours || restaurant.deliveryMinutesMin !== null) && (
          <section aria-labelledby="restaurant-information-heading">
            <UiTitle id="restaurant-information-heading" order={2} size="h3">Restaurant information</UiTitle>
            {restaurant.openingHours && <UiText mt="sm">Hours: {restaurant.openingHours}</UiText>}
            {restaurant.deliveryMinutesMin !== null && restaurant.deliveryMinutesMax !== null &&
              <UiText>Estimated delivery: {restaurant.deliveryMinutesMin}–{restaurant.deliveryMinutesMax} min</UiText>}
          </section>
        )}
        <RestaurantMenu id="restaurant-menu" restaurant={{
          restaurantId: restaurant.id,
          restaurantName: restaurant.name,
          sampleData: restaurant.sampleData,
        }} items={restaurant.menu} orderingEnabled={restaurant.orderingEnabled} />
      </UiStack>
    </div>
  )
}

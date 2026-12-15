import { useEffect, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { UiTextInput } from '../components/form-controls'
import { UiImage } from '../components/UiImage'
import { UiAlert, UiBadge, UiButton, UiCard, UiGroup, UiSimpleGrid, UiStack, UiText, UiTitle } from '../components/ui'

type Restaurant = { id: string; name: string; cuisine: string; location: string; logoUrl: string | null; sampleData: boolean }
type RestaurantPage = { items: Restaurant[]; page: number; totalPages: number; totalElements: number }
type LoadState = { status: 'loading' } | { status: 'error' } | { status: 'loaded'; data: RestaurantPage }

function isRestaurantPage(value: unknown): value is RestaurantPage {
  if (typeof value !== 'object' || value === null) return false
  const data = value as Record<string, unknown>
  return Array.isArray(data.items) && data.items.every((item: unknown) => {
    if (typeof item !== 'object' || item === null) return false
    const restaurant = item as Record<string, unknown>
    return ['id', 'name', 'cuisine', 'location'].every(key => typeof restaurant[key] === 'string') &&
      (restaurant.logoUrl === null || typeof restaurant.logoUrl === 'string') && typeof restaurant.sampleData === 'boolean'
  }) && Number.isSafeInteger(data.page) && Number.isSafeInteger(data.totalPages) &&
    Number.isSafeInteger(data.totalElements) && Number(data.page) >= 0 &&
    Number(data.totalPages) >= 0 && Number(data.totalElements) >= 0
}

export function RestaurantsPage() {
  const [input, setInput] = useState('')
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const [retry, setRetry] = useState(0)
  const [state, setState] = useState<LoadState>({ status: 'loading' })

  useEffect(() => {
    const controller = new AbortController()
    const params = new URLSearchParams({ search, page: String(page), size: '9' })
    fetch(`/api/restaurants?${params}`, { signal: controller.signal })
      .then(async response => {
        if (!response.ok) throw new Error(`Restaurant request failed: ${response.status}`)
        const data: unknown = await response.json()
        if (!isRestaurantPage(data) || data.page !== page) throw new Error('Invalid restaurant response')
        setState({ status: 'loaded', data })
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        console.error('Unable to load restaurants', error)
        setState({ status: 'error' })
      })
    return () => controller.abort()
  }, [search, page, retry])

  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (page !== 0 || search !== input.trim()) setState({ status: 'loading' })
    setPage(0)
    setSearch(input.trim())
  }

  return (
    <section className="restaurants-page" aria-labelledby="restaurants-heading">
      <UiStack gap="lg">
        <div>
          <UiTitle id="restaurants-heading" order={1}>Restaurants</UiTitle>
          <UiText c="dimmed">Find restaurants by name, cuisine, or location.</UiText>
        </div>
        <search>
          <form onSubmit={submitSearch}>
            <UiGroup align="end" className="restaurant-search-row">
              <UiTextInput id="restaurant-search" className="restaurant-search-field" name="search" type="search" label="Search restaurants"
                placeholder="Name, cuisine, or location" value={input} maxLength={200}
                onChange={event => setInput(event.currentTarget.value)} />
              <UiButton id="restaurant-search-submit" type="submit">Search</UiButton>
            </UiGroup>
          </form>
        </search>
        {state.status === 'loading' && <p role="status">Loading restaurants...</p>}
        {state.status === 'error' && (
          <UiAlert color="red" role="alert" title="Unable to load restaurants">
            <UiText>Check your connection and try again.</UiText>
            <UiButton id="restaurant-retry" type="button" mt="sm" onClick={() => {
              setState({ status: 'loading' })
              setRetry(value => value + 1)
            }}>Try again</UiButton>
          </UiAlert>
        )}
        {state.status === 'loaded' && (
          <>
            <div role="status">
              {state.data.items.length === 0 ? 'No restaurants found.' : `${state.data.totalElements} restaurants found.`}
            </div>
            {state.data.items.length > 0 && (
              <UiSimpleGrid cols={{ base: 1, sm: 2, md: 3 }} spacing="md">
                {state.data.items.map(restaurant => (
                  <UiCard key={restaurant.id} component="article" withBorder radius="md" padding="lg" className="restaurant-card">
                    <UiImage src={restaurant.logoUrl} kind="restaurant" />
                    <div className="restaurant-card-body">
                      <UiTitle order={2} size="h4">
                        <Link className="restaurant-card-link" to={`/restaurants/${encodeURIComponent(restaurant.id)}`}>{restaurant.name}</Link>
                      </UiTitle>
                      <UiText size="sm">{restaurant.cuisine}</UiText>
                      <UiText size="sm" c="dimmed">{restaurant.location}</UiText>
                      {restaurant.sampleData && <UiBadge variant="light" size="sm" mt={4}>Sample data</UiBadge>}
                    </div>
                  </UiCard>
                ))}
              </UiSimpleGrid>
            )}
            {(state.data.totalPages > 0 || page > 0) && (
              <nav className="restaurant-pagination" aria-label="Restaurant pages">
                <UiGroup>
                  <UiButton id="restaurant-previous-page" type="button" variant="light" disabled={page === 0} onClick={() => {
                    setState({ status: 'loading' })
                    setPage(value => value - 1)
                  }}>Previous page</UiButton>
                  <UiText>Page {page + 1}{state.data.totalPages > 0 && ` of ${state.data.totalPages}`}</UiText>
                  <UiButton id="restaurant-next-page" type="button" variant="light" disabled={page + 1 >= state.data.totalPages} onClick={() => {
                    setState({ status: 'loading' })
                    setPage(value => value + 1)
                  }}>Next page</UiButton>
                </UiGroup>
              </nav>
            )}
          </>
        )}
      </UiStack>
    </section>
  )
}

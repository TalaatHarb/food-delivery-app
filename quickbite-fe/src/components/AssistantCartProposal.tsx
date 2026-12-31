import { useState } from 'react'
import { Link } from 'react-router-dom'
import type { CartProposal } from '../assistant/assistantApi'
import { useCart, type AddItemResult } from '../cart/CartContext'
import { formatPrice } from '../cart/formatPrice'
import { UiButton, UiCard, UiText } from './ui'
import { useElementId } from './useElementId'

const problems = {
  'different-restaurant': 'Your cart has items from another restaurant. Finish or clear it, then try again.',
  'different-currency': 'Your cart has items in another currency. Clear it, then try again.',
  'quantity-limit': 'A cart can hold at most 99 portions of a dish.',
}

export function AssistantCartProposal({ id: providedId, proposal, onLeave }: {
  id?: string, proposal: CartProposal, onLeave?: () => void
}) {
  const id = useElementId(providedId)
  const { addItem } = useCart()
  const [result, setResult] = useState<AddItemResult | null>(null)
  const { restaurant, item, quantity } = proposal

  return (
    <UiCard id={id} withBorder radius="md" padding="sm">
      <UiText id={`${id}-summary`} size="sm">
        <strong>{quantity} × {item.name}</strong><br />
        {restaurant.restaurantName} · {formatPrice(item.priceMinor * quantity, item.currency)}
        {restaurant.sampleData && ' · Demo'}
      </UiText>
      <UiButton id={`${id}-add`} type="button" mt="xs" aria-describedby={`${id}-summary`} disabled={result === 'added'}
        onClick={() => setResult(addItem(restaurant, item, quantity))}>Add to cart</UiButton>
      <div id={`${id}-status`} role="status">
        {result && <UiText id={`${id}-result`} size="sm" mt="xs">
          {result === 'added' ? 'Added to your cart.' : problems[result]}{' '}
          <Link id={`${id}-view`} to="/cart" onClick={onLeave}>View cart</Link>
        </UiText>}
      </div>
    </UiCard>
  )
}

import { useState } from 'react'
import { UiAlert, UiButton, UiCard, UiSimpleGrid, UiStack, UiText, UiTitle } from './ui'
import { UiImage } from './UiImage'
import { useElementId } from './useElementId'
import { useCart } from '../cart/CartContext'
import { formatPrice } from '../cart/formatPrice'

export type MenuItem = {
  id: string
  name: string
  category: string
  description: string | null
  priceMinor: number
  currency: string
  imageUrl: string | null
}

export function RestaurantMenu({ id: providedId, items, restaurant, orderingEnabled }: {
  id?: string
  items: MenuItem[]
  restaurant: { restaurantId: string; restaurantName: string; sampleData: boolean }
  orderingEnabled: boolean
}) {
  const id = useElementId(providedId)
  const { addItem } = useCart()
  const [cartError, setCartError] = useState<'different-restaurant' | 'different-currency' | null>(null)
  return (
    <section id={id} aria-labelledby={`${id}-heading`}>
      <UiStack gap="md">
        <UiTitle id={`${id}-heading`} order={2}>Menu</UiTitle>
        {cartError === 'different-restaurant' && (
          <UiAlert color="orange" role="alert" title="One restaurant per cart">
            Your cart already contains items from another restaurant. Finish or clear that cart before adding these items.
          </UiAlert>
        )}
        {cartError === 'different-currency' && (
          <UiAlert color="orange" role="alert" title="One currency per cart">
            Your cart contains items in another currency. Clear it before adding these items.
          </UiAlert>
        )}
        {items.length === 0 ? <UiText>No menu items available yet.</UiText> : (
          <UiSimpleGrid cols={{ base: 1, sm: 2 }} spacing="md">
            {items.map((item, index) => (
              <UiCard id={`${id}-item-${index}`} key={item.id} component="article" withBorder radius="md" padding="md" className="menu-card">
                <UiImage id={`${id}-item-${index}-image`} src={item.imageUrl} kind="food" />
                <UiStack gap="xs">
                  <UiText size="sm" c="dimmed">{item.category}</UiText>
                  <UiTitle order={3} size="h4">{item.name}</UiTitle>
                  {item.description && <UiText>{item.description}</UiText>}
                  <UiText fw={700}>{formatPrice(item.priceMinor, item.currency)}</UiText>
                  {orderingEnabled && (
                    <UiButton id={`${id}-add-${item.id}`} type="button" onClick={() => {
                      const result = addItem(restaurant, item)
                      setCartError(result === 'added' ? null : result)
                    }}>Add {item.name} to cart</UiButton>
                  )}
                </UiStack>
              </UiCard>
            ))}
          </UiSimpleGrid>
        )}
      </UiStack>
    </section>
  )
}

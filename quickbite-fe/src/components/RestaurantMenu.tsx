import { useState } from 'react'
import { UiButton, UiCard, UiSimpleGrid, UiStack, UiText, UiTitle } from './ui'
import { UiImage } from './UiImage'
import { useElementId } from './useElementId'
import { useCart, type AddItemResult } from '../cart/CartContext'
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
  const { addItem, cart } = useCart()
  const [feedback, setFeedback] = useState<{ itemId: string; result: AddItemResult } | null>(null)
  return (
    <section id={id} aria-labelledby={`${id}-heading`}>
      <UiStack gap="md">
        <UiTitle id={`${id}-heading`} order={2}>Menu</UiTitle>
        {items.length === 0 ? <UiText>No menu items available yet.</UiText> : groupByCategory(items).map(([category, entries], groupIndex) => (
          <section key={category} className="menu-category" aria-labelledby={`${id}-category-${groupIndex}`}>
            <UiTitle id={`${id}-category-${groupIndex}`} order={3} size="h4" className="menu-category-heading">{category}</UiTitle>
          <UiSimpleGrid cols={{ base: 1, sm: 2 }} spacing="md">
            {entries.map(({ item, index }) => (
              <UiCard id={`${id}-item-${index}`} key={item.id} component="article" withBorder radius="md" padding="md" className="menu-card">
                <UiImage id={`${id}-item-${index}-image`} src={item.imageUrl} kind="food" />
                <UiStack gap="xs" className="menu-card-body">
                  <UiTitle order={4} size="h5">{item.name}</UiTitle>
                  {item.description && <UiText size="sm" c="dimmed">{item.description}</UiText>}
                  <UiText fw={700}>{formatPrice(item.priceMinor, item.currency)}</UiText>
                  {orderingEnabled && (
                    <UiButton id={`${id}-add-${item.id}`} type="button" onClick={() => {
                      const result = addItem(restaurant, item)
                      setFeedback({ itemId: item.id, result })
                    }}>Add {item.name} to cart</UiButton>
                  )}
                  {orderingEnabled && (
                    <div id={`${id}-feedback-${item.id}`} role="status" className="menu-feedback">
                      {feedback?.itemId === item.id && (
                        feedback.result === 'added'
                          ? `${item.name} added to cart. ${cart?.items.find(entry => entry.id === item.id)?.quantity ?? 0} in cart.`
                          : feedback.result === 'quantity-limit'
                            ? `Maximum of 99 portions of ${item.name} per cart.`
                            : feedback.result === 'different-restaurant'
                              ? 'Your cart contains items from another restaurant. Finish or clear it before adding this item.'
                              : 'Your cart contains items in another currency. Clear it before adding this item.'
                      )}
                    </div>
                  )}
                </UiStack>
              </UiCard>
            ))}
          </UiSimpleGrid>
          </section>
        ))}
      </UiStack>
    </section>
  )
}

function groupByCategory(items: MenuItem[]) {
  const groups = new Map<string, Array<{ item: MenuItem; index: number }>>()
  items.forEach((item, index) => {
    const category = item.category.trim() || 'Other'
    groups.set(category, [...(groups.get(category) ?? []), { item, index }])
  })
  return [...groups.entries()]
}

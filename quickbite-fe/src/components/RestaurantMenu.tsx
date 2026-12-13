import { UiCard, UiSimpleGrid, UiStack, UiText, UiTitle } from './ui'
import { UiImage } from './UiImage'
import { useElementId } from './useElementId'

export type MenuItem = {
  id: string
  name: string
  category: string
  description: string | null
  priceMinor: number
  currency: string
  imageUrl: string | null
}

export function RestaurantMenu({ id: providedId, items }: { id?: string; items: MenuItem[] }) {
  const id = useElementId(providedId)
  return (
    <section id={id} aria-labelledby={`${id}-heading`}>
      <UiStack gap="md">
        <UiTitle id={`${id}-heading`} order={2}>Menu</UiTitle>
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
                </UiStack>
              </UiCard>
            ))}
          </UiSimpleGrid>
        )}
      </UiStack>
    </section>
  )
}

function formatPrice(minor: number, currency: string) {
  const formatter = new Intl.NumberFormat('en', { style: 'currency', currency })
  const fractionDigits = formatter.resolvedOptions().maximumFractionDigits
  if (fractionDigits === undefined) throw new Error(`Unknown currency precision: ${currency}`)
  return formatter.format(minor / 10 ** fractionDigits)
}

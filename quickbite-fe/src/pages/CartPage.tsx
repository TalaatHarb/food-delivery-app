import { Link } from 'react-router-dom'
import { UiButton, UiCard, UiGroup, UiStack, UiText, UiTitle } from '../components/ui'
import { useCart } from '../cart/CartContext'
import { formatPrice } from '../cart/formatPrice'

export function CartPage() {
  const { cart, itemCount, updateQuantity, removeItem } = useCart()

  return (
    <section aria-labelledby="cart-heading">
      <UiStack gap="lg">
        <UiTitle id="cart-heading" order={1}>Your cart</UiTitle>
        {!cart ? (
          <UiStack align="flex-start">
            <UiText>Your cart is empty.</UiText>
            <UiButton id="cart-browse" component={Link} to="/restaurants" size="md" className="cta-button">
              Browse restaurants
            </UiButton>
          </UiStack>
        ) : (
          <div className="cart-layout">
            <UiStack gap="md" className="cart-items">
              <UiText c="dimmed">From {cart.restaurantName}{cart.sampleData ? ' (sample restaurant)' : ''}</UiText>
              {cart.items.map(item => (
                <UiCard key={item.id} component="article" withBorder padding="md" className="cart-item">
                  <div className="cart-item-info">
                    <UiTitle order={2} size="h4">{item.name}</UiTitle>
                    <UiText size="sm" c="dimmed">{formatPrice(item.priceMinor, item.currency)} each</UiText>
                  </div>
                  <div className="cart-item-controls">
                    <label className="cart-quantity">
                      <span>Quantity<span className="visually-hidden"> for {item.name}</span></span>
                      <input
                        id={`cart-qty-${item.id}`}
                        type="number"
                        min={1}
                        max={99}
                        value={item.quantity}
                        onChange={event => {
                          const value = event.currentTarget.value
                          if (value !== '') updateQuantity(item.id, Number(value))
                        }}
                      />
                    </label>
                    <UiText fw={700} className="cart-item-total">{formatPrice(item.priceMinor * item.quantity, item.currency)}</UiText>
                    <UiButton id={`cart-remove-${item.id}`} type="button" variant="subtle" color="red"
                      aria-label={`Remove ${item.name}`} onClick={() => removeItem(item.id)}>Remove</UiButton>
                  </div>
                </UiCard>
              ))}
            </UiStack>
            <UiCard component="aside" withBorder padding="lg" className="cart-summary" aria-labelledby="cart-summary-heading">
              <UiStack gap="sm">
                <UiTitle id="cart-summary-heading" order={2} size="h4">Order summary</UiTitle>
                <UiGroup justify="space-between">
                  <UiText fw={700}>Item subtotal</UiText>
                  <UiText id="cart-subtotal" fw={700}>{formatPrice(cart.items.reduce((sum, item) => sum + item.priceMinor * item.quantity, 0), cart.items[0].currency)}</UiText>
                </UiGroup>
                <UiText size="sm" c="dimmed">{itemCount} item{itemCount === 1 ? '' : 's'} in your cart. Delivery and tax are calculated at checkout.</UiText>
                <UiButton id="cart-checkout" component={Link} to="/checkout" size="md" fullWidth className="cart-checkout-button">
                  Checkout
                </UiButton>
              </UiStack>
            </UiCard>
          </div>
        )}
      </UiStack>
    </section>
  )
}

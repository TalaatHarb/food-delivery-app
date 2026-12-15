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
          <UiStack>
            <UiText>Your cart is empty.</UiText>
            <Link to="/restaurants">Browse restaurants</Link>
          </UiStack>
        ) : (
          <>
            <UiText>From {cart.restaurantName}{cart.sampleData ? ' (sample restaurant)' : ''}</UiText>
            {cart.items.map(item => (
              <UiCard key={item.id} component="article" withBorder padding="md">
                <UiStack gap="sm">
                  <UiTitle order={2} size="h3">{item.name}</UiTitle>
                  <UiText>{formatPrice(item.priceMinor, item.currency)} each</UiText>
                  <label className="cart-quantity">
                    <span>Quantity for {item.name}</span>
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
                  <UiText fw={700}>{formatPrice(item.priceMinor * item.quantity, item.currency)}</UiText>
                  <UiButton id={`cart-remove-${item.id}`} type="button" variant="subtle"
                    onClick={() => removeItem(item.id)}>Remove {item.name}</UiButton>
                </UiStack>
              </UiCard>
            ))}
            <UiGroup justify="space-between">
              <UiText fw={700}>Item subtotal</UiText>
              <UiText id="cart-subtotal" fw={700}>{formatPrice(cart.items.reduce((sum, item) => sum + item.priceMinor * item.quantity, 0), cart.items[0].currency)}</UiText>
            </UiGroup>
            <UiText size="sm" c="dimmed">{itemCount} item{itemCount === 1 ? '' : 's'} in your cart. Delivery and tax are calculated at checkout.</UiText>
            <UiButton id="cart-checkout" component={Link} to="/checkout" size="md" fullWidth className="cart-checkout-button">
              Checkout
            </UiButton>
          </>
        )}
      </UiStack>
    </section>
  )
}

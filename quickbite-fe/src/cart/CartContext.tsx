import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import type { MenuItem } from '../components/RestaurantMenu'

/* oxlint-disable react/only-export-components -- Context hook is exported with its provider. */
const STORAGE_KEY = 'quickbite.guest-cart.v1'

export type CartItem = MenuItem & { quantity: number }
export type Cart = {
  restaurantId: string
  restaurantName: string
  sampleData: boolean
  items: CartItem[]
}

type CartContextValue = {
  cart: Cart | null
  itemCount: number
  addItem: (restaurant: Omit<Cart, 'items'>, item: MenuItem, quantity?: number) => AddItemResult
  updateQuantity: (itemId: string, quantity: number) => void
  removeItem: (itemId: string) => void
  clearCart: () => void
}

export type AddItemResult = 'added' | 'different-restaurant' | 'different-currency' | 'quantity-limit'
const CartContext = createContext<CartContextValue | null>(null)

export function isCartItem(value: unknown): value is CartItem {
  if (typeof value !== 'object' || value === null) return false
  const item = value as Record<string, unknown>
  return typeof item.id === 'string' && typeof item.name === 'string' &&
    typeof item.category === 'string' &&
    (item.description === null || typeof item.description === 'string') &&
    Number.isSafeInteger(item.priceMinor) && Number(item.priceMinor) >= 0 &&
    typeof item.currency === 'string' && /^[A-Z]{3}$/.test(item.currency) &&
    (item.imageUrl === null || typeof item.imageUrl === 'string') &&
    Number.isInteger(item.quantity) && Number(item.quantity) >= 1 && Number(item.quantity) <= 99
}

function readCart(): Cart | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return null
    const value: unknown = JSON.parse(raw)
    if (typeof value !== 'object' || value === null) throw new Error('Cart data is not an object')
    const cart = value as Record<string, unknown>
    if (typeof cart.restaurantId !== 'string' || typeof cart.restaurantName !== 'string' ||
      typeof cart.sampleData !== 'boolean' || !Array.isArray(cart.items)) {
      throw new Error('Cart data has an invalid shape')
    }
    const items = cart.items.filter(isCartItem)
    if (items.length !== cart.items.length ||
      (items.length > 0 && !items.every(item => item.currency === items[0].currency))) {
      throw new Error('Cart data has an invalid shape')
    }
    return { restaurantId: cart.restaurantId, restaurantName: cart.restaurantName,
      sampleData: cart.sampleData, items }
  } catch (error) {
    console.error('Unable to restore the saved cart', error)
    localStorage.removeItem(STORAGE_KEY)
    return null
  }
}

export function CartProvider({ children }: { children: ReactNode }) {
  const [cart, setCart] = useState<Cart | null>(readCart)
  const itemCount = cart?.items.reduce((count, item) => count + item.quantity, 0) ?? 0

  useEffect(() => {
    if (cart) localStorage.setItem(STORAGE_KEY, JSON.stringify(cart))
    else localStorage.removeItem(STORAGE_KEY)
  }, [cart])

  const value: CartContextValue = {
    cart,
    itemCount,
    addItem: (restaurant, item, quantity = 1) => {
      if (cart && cart.restaurantId !== restaurant.restaurantId) return 'different-restaurant'
      if (cart?.items.some(entry => entry.currency !== item.currency)) return 'different-currency'
      if ((cart?.items.find(entry => entry.id === item.id)?.quantity ?? 0) + quantity > 99) return 'quantity-limit'
      setCart(current => {
        const existing = current?.items.find(entry => entry.id === item.id)
        const items = existing
          ? current!.items.map(entry => entry.id === item.id
            ? { ...entry, quantity: Math.min(entry.quantity + quantity, 99) } : entry)
          : [...(current?.items ?? []), { ...item, quantity }]
        return { ...restaurant, items }
      })
      return 'added'
    },
    updateQuantity: (itemId, quantity) => setCart(current => {
      if (!current) return null
      if (quantity <= 0) {
        const items = current.items.filter(item => item.id !== itemId)
        return items.length ? { ...current, items } : null
      }
      if (quantity > 99 || !Number.isInteger(quantity)) return current
      return { ...current, items: current.items.map(item => item.id === itemId ? { ...item, quantity } : item) }
    }),
    removeItem: itemId => setCart(current => {
      if (!current) return null
      const items = current.items.filter(item => item.id !== itemId)
      return items.length ? { ...current, items } : null
    }),
    clearCart: () => setCart(null),
  }

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>
}

export function useCart() {
  const value = useContext(CartContext)
  if (!value) throw new Error('useCart must be used within CartProvider')
  return value
}

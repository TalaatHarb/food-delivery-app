import { expect, type Page } from '@playwright/test'

const restaurant = {
  id: 'alpha',
  name: 'Alpha',
  cuisine: 'Italian',
  location: 'Cairo',
  logoUrl: null,
  description: 'Illustrative restaurant',
  openingHours: 'Daily 10:00–22:00 (Africa/Cairo)',
  deliveryMinutesMin: 30,
  deliveryMinutesMax: 45,
  sampleData: true,
  orderingEnabled: true,
  menu: [{
    id: 'pizza',
    name: 'Pizza',
    category: 'Mains',
    description: 'Tomato pizza',
    priceMinor: 12000,
    currency: 'EGP',
    imageUrl: null,
  }],
}

export class CartCheckoutPage {
  constructor(readonly page: Page) {}

  async openOrderableRestaurant() {
    await this.page.route('**/api/restaurants/alpha', route => route.fulfill({ json: restaurant }))
    await this.page.goto('/restaurants/alpha')
  }

  async addPortions(name: string, quantity: number) {
    const item = this.page.locator('article').filter({ hasText: name })
    for (let index = 0; index < quantity; index++) {
      await item.getByRole('button', { name: `Add ${name} to cart` }).click()
    }
  }

  async checkAddedFeedback(name: string, quantity: number) {
    const item = this.page.locator('article').filter({ hasText: name })
    await expect(item.getByRole('status')).toHaveText(
      `${name} added to cart. ${quantity} in cart.`,
    )
  }

  async setCartQuantity(name: string, quantity: number) {
    await this.addPortions(name, 1)
    await this.openCart()
    await this.page.getByLabel(`Quantity for ${name}`).fill(String(quantity))
    await this.page.goto('/restaurants/alpha')
  }

  async checkQuantityLimit(name: string) {
    const item = this.page.locator('article').filter({ hasText: name })
    await expect(item.getByRole('status')).toHaveText(
      `Maximum of 99 portions of ${name} per cart.`,
    )
  }

  async openCart() {
    await this.page.locator('#app-header-cart').click()
  }

  async checkPortionsAndSubtotal(quantity: number) {
    await expect(this.page.getByRole('heading', { name: 'Your cart' })).toBeVisible()
    await expect(this.page.getByLabel('Quantity for Pizza')).toHaveValue(String(quantity))
    await expect(this.page.locator('#cart-subtotal')).toContainText(`EGP ${(120 * quantity).toFixed(2)}`)
  }

  async openCheckoutAsGuest() {
    await this.openCart()
    await this.page.getByRole('link', { name: 'Checkout' }).click()
  }

  async checkSignInRequired() {
    await expect(this.page.getByRole('heading', { name: 'Sign in to checkout' })).toBeVisible()
    await expect(this.page.getByRole('button', { name: 'Sign in with QuickBite' })).toBeVisible()
    await expect(this.page.getByRole('button', { name: 'Place order' })).toHaveCount(0)
  }

  async checkCartStillAvailable() {
    await this.openCart()
    await expect(this.page.getByText('Pizza', { exact: true })).toBeVisible()
    await expect(this.page.getByLabel('Quantity for Pizza')).toHaveValue('1')
  }
}

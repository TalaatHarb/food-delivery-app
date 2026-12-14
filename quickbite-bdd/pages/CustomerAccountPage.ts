import { expect, type Page } from '@playwright/test'

export class CustomerAccountPage {
  constructor(private readonly page: Page) {}

  async installSession() {
    await this.page.addInitScript(() => {
      sessionStorage.setItem('oidc.user:https://quickbite-uaa.talaatharb.net/realms/quickbite:quickbite-web', JSON.stringify({
        access_token: 'test-token', token_type: 'Bearer', expires_at: Math.floor(Date.now() / 1000) + 3600,
        profile: { sub: 'test-customer', name: 'Test Customer' },
      }))
    })
    await this.page.route('**/api/orders/addresses', route => route.fulfill({ json: [{
      contactName: 'Test Customer', phone: '01234567890', governorate: 'Cairo', area: 'Zamalek',
      streetAddress: 'Example Street', building: '1', apartment: null, instructions: null,
    }] }))
    await this.page.route('**/api/orders?page=*', route => route.fulfill({ json: {
      items: [{ id: 'order-1', restaurantName: 'Alpha', sampleData: true, status: 'DEMO_ONLY',
        currency: 'EGP', totalMinor: 12000, createdAt: '2026-01-01T10:00:00Z' }],
      page: 0, hasNext: false,
    } }))
  }

  async openOrders() {
    await this.page.goto('/')
    await this.page.getByRole('link', { name: 'My orders' }).click()
  }

  async checkOrders() {
    await expect(this.page.getByText('Test Customer')).toBeVisible()
    await expect(this.page.getByText('DEMO_ONLY')).toBeVisible()
    await expect(this.page.getByRole('link', { name: /Alpha/ })).toHaveAttribute('href', '/orders/order-1')
    await this.page.setViewportSize({ width: 320, height: 800 })
    await this.page.evaluate(() => { document.documentElement.style.fontSize = '200%' })
    const dimensions = await this.page.evaluate(() => ({
      scroll: document.documentElement.scrollWidth, visible: document.documentElement.clientWidth,
    }))
    expect(dimensions.scroll).toBeLessThanOrEqual(dimensions.visible)
  }

  async selectAddress() {
    await this.page.getByLabel('Saved delivery address').selectOption({ index: 1 })
  }

  async checkAddress() {
    await expect(this.page.getByLabel('Street address')).toHaveValue('Example Street')
    await expect(this.page.getByLabel('Contact name')).toHaveValue('Test Customer')
  }

  async failOrdersOnce() {
    await this.page.route('**/api/orders?page=*', route => route.fulfill({ status: 503 }))
  }

  async retryOrders() {
    await expect(this.page.getByRole('alert')).toContainText('Unable to load orders')
    await this.page.unroute('**/api/orders?page=*')
    await this.page.route('**/api/orders?page=*', route => route.fulfill({ json: {
      items: [], page: 0, hasNext: false,
    } }))
    await this.page.getByRole('button', { name: 'Try again' }).click()
    await expect(this.page.getByText('No orders on this page.')).toBeVisible()
  }
}

import { expect, type Page } from '@playwright/test'

type Tracking = {
  orderId: string; sampleData: boolean; status: string | null; nextStatus: string | null
  driverName: string | null; location: { latitude: number; longitude: number; updatedAt: string } | null
  updatedAt: string; version: number
}

export class DeliveryTrackingPage {
  private tracking: Tracking = {
    orderId: 'tracked-order', sampleData: true, status: 'OUT_FOR_DELIVERY', nextStatus: 'DELIVERED',
    driverName: 'Example Driver', location: { latitude: 30.0444, longitude: 31.2357, updatedAt: '2026-12-15T08:00:00Z' },
    updatedAt: '2026-12-15T08:00:00Z', version: 0,
  }
  private unavailable = false
  constructor(private readonly page: Page) {}

  async installSession(admin: boolean) {
    const token = `test.${Buffer.from(JSON.stringify({ realm_access: { roles: admin ? ['ADMIN'] : ['CUSTOMER'] } })).toString('base64url')}.signature`
    await this.page.addInitScript(token => {
      sessionStorage.setItem('oidc.user:https://quickbite-uaa.talaatharb.net/realms/quickbite:quickbite-web', JSON.stringify({
        access_token: token, token_type: 'Bearer', expires_at: Math.floor(Date.now() / 1000) + 3600,
        profile: { sub: 'test-user', name: 'Test User' },
      }))
    }, token)
    await this.page.route('https://tile.openstreetmap.org/**', route => route.abort())
    await this.page.route('**/api/orders/tracked-order', route => route.fulfill({ json: {
      id: 'tracked-order', restaurantName: 'Alpha', sampleData: true, status: 'DEMO_ONLY',
      paymentMethod: 'CASH_ON_DELIVERY', currency: 'EGP', totalMinor: 16180,
      items: [{ name: 'Pizza', quantity: 1, lineTotalMinor: 12000 }],
    } }))
    await this.page.route('**/api/orders/tracked-order/tracking', route => this.unavailable
      ? route.fulfill({ status: 503, json: { detail: 'Tracking temporarily unavailable' } })
      : route.fulfill({ json: this.tracking }))
    if (admin) {
      this.tracking = { ...this.tracking, status: null, nextStatus: 'AWAITING_RESTAURANT', driverName: null, location: null }
      await this.page.route('**/api/admin/orders?*', route => route.fulfill({ json: {
        items: [{ id: 'tracked-order', restaurantName: 'Alpha', sampleData: true, status: 'DEMO_ONLY',
          currency: 'EGP', totalMinor: 16180, createdAt: '2026-12-15T08:00:00Z', tracking: this.tracking }],
        page: 0, hasNext: false,
      } }))
      await this.page.route('**/api/admin/orders/statistics', route => route.fulfill({ json: {
        realTotal: 0, demoTotal: 1, real: [],
        demo: [{ status: this.tracking.status ?? 'NOT_STARTED', count: 1 }],
      } }))
      await this.page.route('**/api/admin/orders/tracked-order/*', async route => {
        const request = route.request()
        if (request.method() === 'PUT') {
          const data = request.postDataJSON()
          if (request.url().endsWith('/status')) this.tracking = { ...this.tracking,
            status: data.status, nextStatus: 'CONFIRMED' }
          if (request.url().endsWith('/driver')) this.tracking = { ...this.tracking, driverName: data.driverName }
          if (request.url().endsWith('/location')) this.tracking = { ...this.tracking,
            location: { latitude: data.latitude, longitude: data.longitude, updatedAt: '2026-12-15T08:01:00Z' } }
          this.tracking = { ...this.tracking, version: this.tracking.version + 1 }
        }
        await route.fulfill({ json: this.tracking })
      })
    }
  }

  async openOrder() { await this.page.goto('/orders/tracked-order') }
  async openAdmin() { await this.page.goto('/admin/orders') }
  failTracking() { this.unavailable = true }

  async checkTracking() {
    await expect(this.page.getByRole('heading', { name: 'Delivery tracking' })).toBeVisible()
    await expect(this.page.getByText('Simulated delivery', { exact: true })).toBeVisible()
    await expect(this.page.getByText('Driver: Example Driver')).toBeVisible()
    await expect(this.page.locator('#order-tracking-location')).toContainText('30.04440, 31.23570')
    await this.page.getByRole('button', { name: 'Show driver map' }).click()
    await expect(this.page.getByRole('region', { name: 'Driver location map' })).toBeVisible()
    await expect(this.page.locator('#order-tracking-map .leaflet-interactive')).toBeVisible()
  }

  changeLocation() {
    this.tracking = { ...this.tracking,
      location: { latitude: 30.05, longitude: 31.24, updatedAt: '2026-12-15T08:02:00Z' } }
  }

  async checkRefreshedLocation() {
    await expect(this.page.locator('#order-tracking-location')).toContainText('30.05000, 31.24000', { timeout: 12_000 })
  }

  async checkStatistics() {
    await expect(this.page.getByRole('heading', { name: 'Real orders (0)' })).toBeVisible()
    await expect(this.page.getByRole('heading', { name: 'Demo orders (1)' })).toBeVisible()
  }

  async startSimulation() {
    await this.page.getByRole('button', { name: 'Manage delivery' }).click()
    await this.page.getByRole('button', { name: 'Start simulation' }).click()
    await expect(this.page.getByRole('status').filter({ hasText: 'Delivery updated.' })).toBeVisible()
  }

  async assignAndLocate() {
    await this.page.getByLabel('Driver name').fill('Example Driver')
    await this.page.getByRole('button', { name: 'Save driver' }).click()
    await expect(this.page.getByText('Driver: Example Driver')).toBeVisible()
    await this.page.getByLabel('Latitude').fill('30.0444')
    await this.page.getByLabel('Longitude').fill('31.2357')
    await this.page.getByRole('button', { name: 'Update demo location' }).click()
  }

  async checkSavedDelivery() {
    await expect(this.page.locator('#admin-tracking-location')).toContainText('30.04440, 31.23570')
    await expect(this.page.getByText('Simulated delivery', { exact: true })).toBeVisible()
    await this.page.setViewportSize({ width: 320, height: 800 })
    await this.page.evaluate(() => { document.documentElement.style.fontSize = '200%' })
    const dimensions = await this.page.evaluate(() => ({
      scroll: document.documentElement.scrollWidth, visible: document.documentElement.clientWidth,
    }))
    expect(dimensions.scroll).toBeLessThanOrEqual(dimensions.visible)
  }

  async checkDenied() {
    await expect(this.page.getByText('Administrator access required', { exact: true })).toBeVisible()
    await expect(this.page.getByRole('button', { name: 'Manage delivery' })).toHaveCount(0)
  }

  async checkError() {
    await expect(this.page.getByRole('alert', { name: 'Unable to refresh tracking' })).toContainText('Tracking temporarily unavailable')
    await expect(this.page.getByText('Order reference: tracked-order')).toBeVisible()
  }

  async retry() {
    this.unavailable = false
    await this.page.getByRole('button', { name: 'Retry tracking' }).click()
  }
}

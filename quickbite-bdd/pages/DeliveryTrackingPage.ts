import { expect, type Page } from '@playwright/test'

const statuses = ['AWAITING_RESTAURANT', 'CONFIRMED', 'PREPARING', 'READY_FOR_PICKUP', 'OUT_FOR_DELIVERY', 'DELIVERED']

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
  private tileReferer: string | undefined
  constructor(private readonly page: Page) {}

  async installSession(admin: boolean) {
    const token = `test.${Buffer.from(JSON.stringify({ realm_access: { roles: admin ? ['ADMIN'] : ['CUSTOMER'] } })).toString('base64url')}.signature`
    await this.page.addInitScript(token => {
      sessionStorage.setItem('oidc.user:https://quickbite-uaa.talaatharb.net/realms/quickbite:quickbite-web', JSON.stringify({
        access_token: token, token_type: 'Bearer', expires_at: Math.floor(Date.now() / 1000) + 3600,
        profile: { sub: 'test-user', name: 'Test User' },
      }))
    }, token)
    await this.page.route('https://tile.openstreetmap.org/**', async route => {
      this.tileReferer ??= (await route.request().allHeaders()).referer ?? ''
      await route.abort()
    })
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
          if (request.url().endsWith('/status')) {
            if (data.status === 'OUT_FOR_DELIVERY' && this.tracking.driverName === null) {
              await route.fulfill({ status: 409, json: { detail: 'Assign a driver first' } })
              return
            }
            const next = statuses[statuses.indexOf(data.status) + 1] ?? null
            this.tracking = { ...this.tracking, status: data.status, nextStatus: next }
          }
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
    const stepper = this.page.getByRole('list', { name: 'Simulated delivery stages' })
    await expect(stepper.getByRole('listitem')).toHaveCount(6)
    await expect(stepper.locator('[aria-current="step"]')).toContainText('Out for delivery')
    await expect(stepper.getByRole('listitem').filter({ hasText: 'Completed' })).toHaveCount(4)
    await expect(this.page.getByText('Step 5 of 6')).toBeVisible()
    await expect(this.page.getByRole('button', { name: /^Mark / })).toHaveCount(0)
    await expect(this.page.locator('#order-tracking-location')).toContainText('30.04440, 31.23570')
    await this.page.getByRole('button', { name: 'Show driver map' }).click()
    await expect(this.page.getByRole('region', { name: 'Driver location map' })).toBeVisible()
    await expect(this.page.locator('#order-tracking-map .leaflet-interactive')).toBeVisible()
    // OpenStreetMap's tile usage policy blocks tile requests that omit the Referer header.
    await expect.poll(() => this.tileReferer).toBe(new URL(this.page.url()).origin + '/')
  }

  async manageDelivery() {
    await this.page.getByRole('button', { name: 'Manage delivery' }).click()
  }

  private get wizard() {
    return this.page.getByRole('region', { name: 'Delivery status wizard' })
  }

  async checkWizardNotStarted() {
    await expect(this.wizard.getByText('Not started', { exact: true })).toBeVisible()
    await expect(this.wizard.getByRole('listitem')).toHaveCount(6)
    await expect(this.wizard.locator('[aria-current="step"]')).toHaveCount(0)
    await expect(this.wizard.getByRole('button', { name: 'Start simulation' })).toBeEnabled()
  }

  async checkWizardStep(step: number, current: string, next: string) {
    await expect(this.wizard.getByText(`Step ${step} of 6: ${current}`)).toBeVisible()
    await expect(this.wizard.locator('[aria-current="step"]')).toContainText(current)
    await expect(this.wizard.locator('[aria-current="step"]')).toContainText('Current step')
    await expect(this.wizard.getByRole('listitem').filter({ hasText: 'Completed' })).toHaveCount(step - 1)
    await expect(this.wizard.getByText(`Next step: ${next}`)).toBeVisible()
    await expect(this.wizard.getByRole('button', { name: `Mark ${next.toLowerCase()}` })).toBeEnabled()
  }

  async advance(name: string) {
    const version = this.tracking.version
    await this.wizard.getByRole('button', { name }).click()
    await expect.poll(() => this.tracking.version).toBeGreaterThan(version)
    await expect(this.page.getByRole('status').filter({ hasText: 'Delivery updated.' })).toBeVisible()
  }

  async advanceToReadyForPickup() {
    for (const name of ['Mark confirmed', 'Mark preparing', 'Mark ready for pickup']) await this.advance(name)
  }

  async checkDriverRequired() {
    await expect(this.wizard.getByText('Step 4 of 6: Ready for pickup')).toBeVisible()
    await expect(this.wizard.getByRole('button', { name: 'Mark out for delivery' })).toBeDisabled()
    await expect(this.wizard.getByText('Assign a driver before marking out for delivery.')).toBeVisible()
  }

  async assignDriver(name: string) {
    await this.page.getByLabel('Driver name').fill(name)
    await this.page.getByRole('button', { name: 'Save driver' }).click()
    await expect(this.page.getByText(`Driver: ${name}`)).toBeVisible()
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
    await this.manageDelivery()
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

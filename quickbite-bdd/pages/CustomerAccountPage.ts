import { expect, type Page } from '@playwright/test'

export class CustomerAccountPage {
  constructor(private readonly page: Page) {}

  async installSession() {
    await this.page.addInitScript(() => {
      sessionStorage.setItem('oidc.user:https://quickbite-uaa.talaatharb.net/realms/quickbite:quickbite-web', JSON.stringify({
        access_token: 'test-token', token_type: 'Bearer', expires_at: Math.floor(Date.now() / 1000) + 3600,
        profile: { sub: 'test-customer', name: 'Test Customer', email: 'customer@example.test' },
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
    await expect(this.page.getByText('DEMO_ONLY')).toHaveCount(0)
    const order = this.page.getByRole('article').filter({ hasText: 'Alpha' })
    await expect(order.getByText('Demo order', { exact: true })).toBeVisible()
    await expect(order.getByText('Status: Demo only — not sent for fulfillment')).toBeVisible()
    await expect(this.page.getByRole('button', { name: 'Next' })).toHaveCount(0)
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

  async mockAccount() {
    let profile = { name: 'Test Customer', phone: '01234567890' }
    let addresses = [{ id: 'address-1', contactName: 'Test Customer', phone: '01234567890',
      governorate: 'Cairo', area: 'Zamalek', streetAddress: 'Example Street', building: '1',
      apartment: null, instructions: null }]
    await this.page.unroute('**/api/orders/addresses')
    await this.page.route('**/api/orders/profile', async route => {
      if (route.request().method() === 'PUT') profile = route.request().postDataJSON()
      await route.fulfill({ json: profile })
    })
    await this.page.route('**/api/orders/addresses**', async route => {
      const method = route.request().method()
      if (method === 'POST') {
        const address = { ...route.request().postDataJSON(), id: 'address-2' }
        addresses = [address, ...addresses]
        await route.fulfill({ status: 201, json: address })
      } else if (method === 'PUT') {
        const address = { ...route.request().postDataJSON(), id: 'address-1' }
        addresses = addresses.map(item => item.id === address.id ? address : item)
        await route.fulfill({ json: address })
      } else if (method === 'DELETE') {
        addresses = addresses.filter(item => !route.request().url().endsWith(item.id))
        await route.fulfill({ status: 204 })
      } else await route.fulfill({ json: addresses })
    })
  }

  async editAccount() {
    await this.page.getByRole('textbox', { name: 'Name', exact: true }).fill('Updated Name')
    await this.page.getByRole('button', { name: 'Save profile' }).click()
    await expect(this.page.getByText('Profile saved.')).toBeVisible()
    await this.page.getByRole('button', { name: 'Edit address' }).click()
    await this.page.getByLabel('Street address').fill('Updated Street')
    await this.page.getByRole('button', { name: 'Save address' }).click()
  }

  async addAddress() {
    await this.page.getByRole('button', { name: 'Add address' }).click()
    await this.page.getByRole('textbox', { name: 'Contact name' }).fill('Test Customer')
    await this.page.getByRole('textbox', { name: 'Contact phone' }).fill('01234567890')
    await this.page.getByRole('textbox', { name: 'Governorate' }).fill('Cairo')
    await this.page.getByRole('textbox', { name: 'Area or neighborhood' }).fill('Dokki')
    await this.page.getByRole('textbox', { name: 'Street address' }).fill('New Street')
    await this.page.getByRole('textbox', { name: 'Building' }).fill('2')
    await this.page.getByRole('button', { name: 'Save address' }).click()
    await expect(this.page.getByText('New Street', { exact: false })).toBeVisible()
  }

  async removeAddress() {
    this.page.once('dialog', dialog => void dialog.accept())
    await this.page.locator('article').filter({ hasText: 'New Street' }).getByRole('button', { name: 'Remove address' }).click()
    await expect(this.page.getByText('New Street', { exact: false })).toHaveCount(0)
    await expect(this.page.getByText('Address removed.')).toBeVisible()
  }
}

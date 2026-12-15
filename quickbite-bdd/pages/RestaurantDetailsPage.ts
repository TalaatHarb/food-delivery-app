import { expect, type Page } from '@playwright/test'

export class RestaurantDetailsPage {
  constructor(readonly page: Page) {}

  async openFromCatalog() {
    await this.page.goto('/restaurants')
    const link = this.page.getByRole('link', { name: 'Alpha' })
    await link.focus()
    await link.press('Enter')
  }

  async openDirectly() { await this.page.goto('/restaurants/alpha') }

  async checkDetails() {
    await expect(this.page.getByRole('heading', { name: 'Alpha', level: 1 })).toBeVisible()
    await expect(this.page.getByText('Sample data', { exact: false })).toBeVisible()
    await expect(this.page.getByText('Daily 10:00–22:00 (Africa/Cairo)')).toBeVisible()
    await expect(this.page.getByText('30–45 min', { exact: false })).toBeVisible()
    await expect(this.page.getByRole('heading', { name: 'Mains', level: 3 })).toBeVisible()
    await expect(this.page.getByRole('heading', { name: 'Pizza' })).toBeVisible()
    await expect(this.page.getByText('EGP 120.00')).toBeVisible()
    await expect(this.page.getByText('Image unavailable')).toHaveCount(2)
    await this.page.setViewportSize({ width: 320, height: 800 })
    await this.page.evaluate(() => { document.documentElement.style.fontSize = '200%' })
    const sizes = await this.page.evaluate(() => ({
      scroll: document.documentElement.scrollWidth, visible: document.documentElement.clientWidth,
    }))
    expect(sizes.scroll).toBeLessThanOrEqual(sizes.visible)
  }
}

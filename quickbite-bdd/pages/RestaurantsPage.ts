import { expect, type Page } from '@playwright/test'

export class RestaurantsPage {
  constructor(readonly page: Page) {}

  async open() { await this.page.goto('/restaurants') }
  async next() { await this.page.getByRole('button', { name: 'Next page' }).click() }
  async search(value: string) {
    await this.page.getByLabel('Search restaurants').fill(value)
    await this.page.getByRole('button', { name: 'Search', exact: true }).click()
  }
  async firstPage() {
    await expect(this.page.getByRole('heading', { name: 'Alpha' })).toBeVisible()
    await expect(this.page.getByText('Page 1 of 2')).toBeVisible()
  }
  async checkLongDetailsFit() {
    await expect(this.page.getByRole('heading', { name: 'A'.repeat(200) })).toBeVisible()
    await this.page.setViewportSize({ width: 320, height: 800 })
    await this.page.evaluate(() => { document.documentElement.style.fontSize = '200%' })
    const dimensions = await this.page.evaluate(() => ({
      scroll: document.documentElement.scrollWidth,
      visible: document.documentElement.clientWidth,
    }))
    expect(dimensions.scroll).toBeLessThanOrEqual(dimensions.visible)
  }
  async searchWithKeyboard() {
    const input = this.page.getByLabel('Search restaurants')
    await input.focus()
    await input.fill('missing')
    await input.press('Enter')
  }
}

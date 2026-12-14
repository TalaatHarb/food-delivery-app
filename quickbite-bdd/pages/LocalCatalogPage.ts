import { expect, type Page } from '@playwright/test'

export class LocalCatalogPage {
  constructor(private readonly page: Page) {}

  async search(query: string) {
    await this.page.goto('/restaurants')
    await this.page.getByLabel('Search restaurants').fill(query)
    await this.page.getByRole('button', { name: 'Search', exact: true }).click()
  }

  async openRestaurant() {
    await this.page.getByRole('link', { name: 'Jo Sushi - Zamalek' }).click()
  }

  async checkRestaurant() {
    await expect(this.page.getByRole('heading', { name: 'Jo Sushi - Zamalek', level: 1 })).toBeVisible()
    await expect(this.page.getByText('Sample data', { exact: false })).toBeVisible()
    await expect(this.page.getByRole('heading', { name: 'Sushi rolls' })).toBeVisible()
    for (const id of ['restaurant-logo', 'restaurant-menu-item-0-image']) {
      const image = this.page.locator(`#${id}`)
      await expect(image).toHaveAttribute('src', /^\/api\/restaurants\//)
      await expect.poll(() => image.evaluate(element =>
        element instanceof HTMLImageElement && element.complete && element.naturalWidth > 0)).toBe(true)
    }
  }
}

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
    const expectNoPageOverflow = async () => {
      const dimensions = await this.page.evaluate(() => ({
        scroll: document.documentElement.scrollWidth,
        visible: document.documentElement.clientWidth,
      }))
      expect(dimensions.scroll).toBeLessThanOrEqual(dimensions.visible)
    }
    await expectNoPageOverflow()
    await this.page.addStyleTag({ content: '.sidebar-link { font-family: monospace; letter-spacing: 0.15em; }' })
    await expectNoPageOverflow()
    for (const name of ['Previous page', 'Next page']) {
      const label = this.page.getByRole('button', { name }).locator('.mantine-Button-label')
      const fits = await label.evaluate(element =>
        element.scrollWidth <= element.clientWidth && element.scrollHeight <= element.clientHeight)
      expect(fits, `${name} label should not be clipped`).toBe(true)
    }
  }
  async searchWithKeyboard() {
    const input = this.page.getByLabel('Search restaurants')
    await input.focus()
    await input.fill('missing')
    await input.press('Enter')
  }
}

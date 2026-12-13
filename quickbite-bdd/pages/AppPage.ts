import type { Locator, Page } from '@playwright/test'

export class AppPage {
  readonly heading: Locator
  readonly homeLink: Locator
  readonly theme: Locator

  constructor(readonly page: Page) {
    this.heading = page.getByRole('heading', { level: 1 })
    this.homeLink = page.getByRole('navigation', { name: 'Main navigation' })
      .getByRole('link', { name: 'Home' })
    this.theme = page.getByLabel('Theme')
  }

  async openHome() {
    await this.page.goto('/')
  }

  async openUnknownPage() {
    await this.page.goto('/page-that-does-not-exist')
  }
}

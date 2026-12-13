import type { Locator, Page } from '@playwright/test'

export class ComponentsPage {
  readonly heading: Locator
  readonly name: Locator
  readonly option: Locator

  constructor(readonly page: Page) {
    this.heading = page.getByRole('heading', { name: 'Component reference' })
    this.name = page.getByRole('textbox', { name: 'Name', exact: true })
    this.option = page.getByRole('combobox', { name: 'Option' })
  }

  async open() {
    await this.page.goto('/dev/components')
  }

  async chooseFirstOption() {
    await this.option.click()
    await this.page.getByRole('option', { name: 'First option' }).click()
  }

  async componentIds() {
    return this.page.locator('[id]').evaluateAll((elements) => elements.map((element) => element.id))
  }

  async exampleButtonIds() {
    return this.page.getByRole('button', { name: 'Example action', exact: true })
      .evaluateAll((elements) => elements.map((element) => element.id))
  }
}

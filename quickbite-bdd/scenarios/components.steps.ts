import { expect } from '@playwright/test'
import { Given, Then, When } from '../common/fixtures'
import { expectResponsiveFields } from '../common/layout'

Given('I open the component reference page', async ({ componentsPage }) => {
  await componentsPage.open()
  await expect(componentsPage.heading).toBeVisible()
})

Then('the example form fields fit the screen', async ({ componentsPage }) => {
  await expectResponsiveFields(componentsPage.page, componentsPage.name, componentsPage.option)
})

When('I choose the first example option', async ({ componentsPage }) => {
  await componentsPage.chooseFirstOption()
})

Then('the selected option is displayed', async ({ componentsPage }) => {
  await expect(componentsPage.option).toHaveValue('First option')
})

Then('component identifiers are unique', async ({ componentsPage }) => {
  const ids = await componentsPage.componentIds()
  expect(new Set(ids).size).toBe(ids.length)
  const buttonIds = await componentsPage.exampleButtonIds()
  expect(buttonIds).toHaveLength(3)
  expect(buttonIds.every(Boolean)).toBe(true)
})

Then('the example form fields have their configured identifiers', async ({ componentsPage }) => {
  await expect(componentsPage.name).toHaveAttribute('id', 'reference-name')
  await expect(componentsPage.option).toHaveAttribute('id', 'reference-option')
})

import { expect } from '@playwright/test'
import { Then, When } from '../common/fixtures'

Then('the theme follows the light device setting', async ({ appPage }) => {
  await expect(appPage.theme).toHaveValue('auto')
  await expect(appPage.page.locator('html')).toHaveAttribute('data-mantine-color-scheme', 'light')
})

When('I choose the dark theme', async ({ appPage }) => {
  await appPage.theme.selectOption('dark')
})

Then('the application uses the dark theme', async ({ appPage }) => {
  await expect(appPage.theme).toHaveValue('dark')
  await expect(appPage.page.locator('html')).toHaveAttribute('data-mantine-color-scheme', 'dark')
})

When('I reload the page', async ({ appPage }) => {
  await appPage.page.reload()
})

When('I choose the system theme', async ({ appPage }) => {
  await appPage.theme.selectOption('auto')
})

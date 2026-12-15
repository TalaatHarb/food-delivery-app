import { expect } from '@playwright/test'
import { Given, Then, When } from '../common/fixtures'

Given('I open the QuickBite home page', async ({ appPage }) => {
  await appPage.openHome()
})

Then('I see the QuickBite welcome page', async ({ appPage }) => {
  await expect(appPage.heading).toHaveText('Food delivery, made simple.')
})

Then('the Home navigation link is current', async ({ appPage }) => {
  await expect(appPage.homeLink).toHaveAttribute('aria-current', 'page')
})

When('I open an unknown page', async ({ appPage }) => {
  await appPage.openUnknownPage()
})

Then('I see the page-not-found message', async ({ appPage }) => {
  await expect(appPage.heading).toHaveText('Page not found.')
})

When('I return home using the navigation', async ({ appPage }) => {
  await appPage.homeLink.click()
})

When('I choose to browse restaurants from the home page', async ({ appPage }) => {
  await appPage.page.route('**/api/restaurants?*', route => route.fulfill({ json: {
    items: [], page: 0, totalPages: 0, totalElements: 0,
  } }))
  await appPage.page.getByRole('main').getByRole('link', { name: 'Browse restaurants' }).click()
})

Then('I see the restaurant catalog page', async ({ appPage }) => {
  await expect(appPage.page).toHaveURL(/\/restaurants$/)
  await expect(appPage.heading).toHaveText('Restaurants')
})

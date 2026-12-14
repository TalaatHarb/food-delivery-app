import { expect, type Page } from '@playwright/test'
import { Given, Then, When } from '../common/fixtures'
import { RestaurantDetailsPage } from '../pages/RestaurantDetailsPage'

const restaurant = {
  id: 'alpha', name: 'Alpha', cuisine: 'Italian', location: 'Cairo', logoUrl: null,
  description: 'Illustrative restaurant', openingHours: 'Daily 10:00–22:00 (Africa/Cairo)',
  deliveryMinutesMin: 30, deliveryMinutesMax: 45, sampleData: true, orderingEnabled: false,
  menu: [{ id: 'pizza', name: 'Pizza', category: 'Mains', description: 'Tomato pizza',
    priceMinor: 12000, currency: 'EGP', imageUrl: null }],
}

async function mockDetails(page: Page, status = 200) {
  await page.route('**/api/restaurants/alpha', route =>
    status === 200 ? route.fulfill({ json: restaurant }) : route.fulfill({ status }))
}

Given('a sample restaurant and menu are available', async ({ page }) => {
  await page.route('**/api/restaurants?*', route => route.fulfill({ json: {
    items: [restaurant], page: 0, totalPages: 1, totalElements: 1,
  } }))
  await mockDetails(page)
})
Given('the restaurant details request initially fails', async ({ page }) => { await mockDetails(page, 503) })
Given('the requested restaurant does not exist', async ({ page }) => { await mockDetails(page, 404) })
Given('a restaurant has no menu and a broken logo', async ({ page }) => {
  await page.route('**/missing-logo.png', route => route.fulfill({ status: 404 }))
  await page.route('**/api/restaurants/alpha', route => route.fulfill({ json: {
    ...restaurant, logoUrl: '/missing-logo.png', menu: [],
    description: null, openingHours: null, deliveryMinutesMin: null, deliveryMinutesMax: null, sampleData: false,
  } }))
})
Given('a restaurant has working images', async ({ page }) => {
  await page.route('**/image.svg', route => route.fulfill({
    contentType: 'image/svg+xml',
    body: '<svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"></svg>',
  }))
  await page.route('**/api/restaurants/alpha', route => route.fulfill({ json: {
    ...restaurant, logoUrl: '/image.svg', menu: [{ ...restaurant.menu[0], imageUrl: '/image.svg' }],
  } }))
})
When('I open the restaurant from the catalog', async ({ page }) => { await new RestaurantDetailsPage(page).openFromCatalog() })
When('I open the restaurant details directly', async ({ page }) => { await new RestaurantDetailsPage(page).openDirectly() })
Then('I see the sample restaurant details and menu', async ({ page }) => { await new RestaurantDetailsPage(page).checkDetails() })
Then('I can retry the restaurant details request', async ({ page }) => {
  await expect(page.getByRole('alert')).toContainText('Unable to load restaurant')
  await page.unroute('**/api/restaurants/alpha')
  await mockDetails(page)
  await page.getByRole('button', { name: 'Try again' }).click()
  await expect(page.getByRole('heading', { name: 'Alpha', level: 1 })).toBeVisible()
})
Then('I see that the restaurant was not found', async ({ page }) => {
  await expect(page.getByRole('heading', { name: 'Restaurant not found' })).toBeVisible()
})
Then('I see the empty menu and image placeholder', async ({ page }) => {
  await expect(page.getByText('No menu items available yet.')).toBeVisible()
  await expect(page.getByRole('img', { name: 'Image unavailable' })).toBeVisible()
  await expect(page.getByText('Sample data')).toHaveCount(0)
})
Then('I see the supplied restaurant and food images', async ({ page }) => {
  for (const id of ['restaurant-logo', 'restaurant-menu-item-0-image']) {
    await expect.poll(() => page.locator(`#${id}`).evaluate(element =>
      element instanceof HTMLImageElement && element.complete && element.naturalWidth > 0)).toBe(true)
  }
})

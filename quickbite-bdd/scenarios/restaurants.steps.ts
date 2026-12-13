import { expect } from '@playwright/test'
import { Given, Then, When } from '../common/fixtures'
import { RestaurantsPage } from '../pages/RestaurantsPage'

Given('the restaurant catalog is available', async ({ page }) => {
  await mockCatalog(page, false)
})
Given('the restaurant catalog initially fails', async ({ page }) => {
  await mockCatalog(page, true)
})
Given('the restaurant catalog contains long details', async ({ page }) => {
  await page.route('**/api/restaurants?*', async route => {
    const search = new URL(route.request().url()).searchParams.get('search')
    await route.fulfill({ json: {
      items: search ? [] : [{ id: '1', name: 'A'.repeat(200), cuisine: 'B'.repeat(200), location: 'C'.repeat(200), logoUrl: null, sampleData: false }],
      page: 0, totalPages: search ? 0 : 1, totalElements: search ? 0 : 1,
    } })
  })
})
When('I open the restaurants page', async ({ page }) => { await new RestaurantsPage(page).open() })
Then('I see the first page of restaurants', async ({ page }) => { await new RestaurantsPage(page).firstPage() })
When('I go to the next restaurant page', async ({ page }) => { await new RestaurantsPage(page).next() })
Then('I see the second page of restaurants', async ({ page }) => {
  await expect(page.getByRole('heading', { name: 'Beta' })).toBeVisible()
  await expect(page.getByText('Page 2 of 2')).toBeVisible()
})
When('I search for {string}', async ({ page }, query: string) => { await new RestaurantsPage(page).search(query) })
Then('I see matching restaurants on the first page', async ({ page }) => {
  await expect(page.getByRole('heading', { name: 'Alpha' })).toBeVisible()
  await expect(page.getByText('Page 1 of 1')).toBeVisible()
})
Then('I see that no restaurants match', async ({ page }) => {
  await expect(page.getByText('No restaurants found.')).toBeVisible()
})
Then('I see a restaurant loading error', async ({ page }) => {
  await expect(page.getByRole('alert')).toContainText('Unable to load restaurants')
})
When('I retry loading restaurants', async ({ page }) => {
  await page.unroute('**/api/restaurants?*')
  await mockCatalog(page, false)
  await page.getByRole('button', { name: 'Try again' }).click()
})
Then('the restaurant cards fit the viewport', async ({ page }) => { await new RestaurantsPage(page).checkLongDetailsFit() })
When('I search using the keyboard', async ({ page }) => { await new RestaurantsPage(page).searchWithKeyboard() })

async function mockCatalog(page: import('@playwright/test').Page, failFirst: boolean) {
  await page.route('**/api/restaurants?*', async route => {
    if (failFirst) {
      await route.fulfill({ status: 503 })
      return
    }
    const url = new URL(route.request().url())
    const search = url.searchParams.get('search')
    const pageNumber = Number(url.searchParams.get('page'))
    const items = search === 'missing' ? [] : [{
      id: pageNumber === 0 ? '1' : '2',
      name: pageNumber === 0 ? 'Alpha' : 'Beta',
      cuisine: 'Italian',
      location: 'Cairo',
      logoUrl: null,
      sampleData: false,
    }]
    await route.fulfill({ json: {
      items, page: pageNumber, totalPages: search === 'missing' ? 0 : search ? 1 : 2,
      totalElements: search === 'missing' ? 0 : search ? 1 : 2,
    } })
  })
}

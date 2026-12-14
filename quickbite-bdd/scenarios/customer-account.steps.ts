import { expect } from '@playwright/test'
import { Given, Then, When } from '../common/fixtures'
import { CustomerAccountPage } from '../pages/CustomerAccountPage'

When('I visit the home page as a guest', async ({ page }) => { await page.goto('/') })
Then('I can sign in from the header', async ({ page }) => {
  await expect(page.locator('#app-header').getByRole('button', { name: 'Sign in' })).toBeVisible()
})
Given('I am a signed-in customer with a previous order', async ({ page }) => {
  await new CustomerAccountPage(page).installSession()
})
When('I open my orders', async ({ page }) => { await new CustomerAccountPage(page).openOrders() })
Then('I see the order status and can open its details', async ({ page }) => {
  await new CustomerAccountPage(page).checkOrders()
})
When('I open checkout', async ({ page }) => { await page.goto('/checkout') })
When('I select a saved delivery address', async ({ page }) => {
  await new CustomerAccountPage(page).selectAddress()
})
Then('the saved address fills the checkout form', async ({ page }) => {
  await new CustomerAccountPage(page).checkAddress()
})
Given('order history is temporarily unavailable', async ({ page }) => {
  await new CustomerAccountPage(page).failOrdersOnce()
})
Then('I can retry loading my orders', async ({ page }) => {
  await new CustomerAccountPage(page).retryOrders()
})

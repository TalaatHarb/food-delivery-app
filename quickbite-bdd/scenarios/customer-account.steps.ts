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
Given('the customer account is available', async ({ page }) => { await new CustomerAccountPage(page).mockAccount() })
When('I open my account', async ({ page }) => { await page.goto('/account') })
When('I change my profile and saved address', async ({ page }) => { await new CustomerAccountPage(page).editAccount() })
Then('I see the saved changes and my read-only email', async ({ page }) => {
  await expect(page.getByRole('textbox', { name: 'Name', exact: true })).toHaveValue('Updated Name')
  await expect(page.getByText('Updated Street', { exact: false })).toBeVisible()
  await expect(page.getByText('customer@example.test')).toBeVisible()
  await expect(page.getByLabel('Email')).toHaveCount(0)
  await page.setViewportSize({ width: 320, height: 800 })
  await page.evaluate(() => { document.documentElement.style.fontSize = '200%' })
  const dimensions = await page.evaluate(() => ({
    scroll: document.documentElement.scrollWidth, visible: document.documentElement.clientWidth,
  }))
  expect(dimensions.scroll).toBeLessThanOrEqual(dimensions.visible)
})
Given('order review rejects the delivery area', async ({ page }) => {
  await page.route('**/api/orders/quote', route => route.fulfill({ status: 409,
    json: { detail: "Delivery address is outside this restaurant's service area" } }))
})
When('I review the order', async ({ page }) => { await page.getByRole('button', { name: 'Review order' }).click() })
Then('I see why the order cannot be reviewed', async ({ page }) => {
  await expect(page.getByRole('alert', { name: 'Checkout could not continue' })).toContainText("Delivery address is outside this restaurant's service area")
})
When('I add an address', async ({ page }) => { await new CustomerAccountPage(page).addAddress() })
Then('I can remove that address', async ({ page }) => { await new CustomerAccountPage(page).removeAddress() })

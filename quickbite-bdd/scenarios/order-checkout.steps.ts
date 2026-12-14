import { Given, Then, When } from '../common/fixtures'
import { CartCheckoutPage } from '../pages/CartCheckoutPage'

Given('an orderable sample restaurant is available', async ({ page }) => {
  await new CartCheckoutPage(page).openOrderableRestaurant()
})

When('I add {int} portion(s) of {string} to my cart', async ({ page }, quantity: number, name: string) => {
  await new CartCheckoutPage(page).addPortions(name, quantity)
})

When('I open checkout as a guest', async ({ page }) => {
  await new CartCheckoutPage(page).openCheckoutAsGuest()
})

Then('my cart contains {int} portions and shows the item subtotal', async ({ page }, quantity: number) => {
  await new CartCheckoutPage(page).openCart()
  await new CartCheckoutPage(page).checkPortionsAndSubtotal(quantity)
})

Then('I am asked to sign in before placing the order', async ({ page }) => {
  await new CartCheckoutPage(page).checkSignInRequired()
})

Then('my cart is still available', async ({ page }) => {
  await new CartCheckoutPage(page).checkCartStillAvailable()
})

import { Given, When, Then } from '../common/fixtures'

Given('I am signed in with a tracked demo order', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.installSession(false)
})
Given('I am an administrator with a demo order', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.installSession(true)
})
Given('the tracking service is unavailable', ({ deliveryTrackingPage }) => {
  deliveryTrackingPage.failTracking()
})
When('I open the tracked order', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.openOrder()
})
When('I open the admin dashboard', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.openAdmin()
})
Then('I see the simulated delivery and driver location', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.checkTracking()
})
When('the demo driver location changes on the server', ({ deliveryTrackingPage }) => {
  deliveryTrackingPage.changeLocation()
})
Then('the customer tracking view refreshes the driver location', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.checkRefreshedLocation()
})
Then('I see separate real and demo statistics', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.checkStatistics()
})
When('I start the demo delivery simulation', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.startSimulation()
})
When('I assign a demo driver and update their location', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.assignAndLocate()
})
Then('the saved demo delivery is visible on the dashboard', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.checkSavedDelivery()
})
Then('I am told that administrator access is required', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.checkDenied()
})
Then('I see a tracking error and my order details', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.checkError()
})
When('I retry delivery tracking', async ({ deliveryTrackingPage }) => {
  await deliveryTrackingPage.retry()
})

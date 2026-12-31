import { Before } from '../common/fixtures'

Before(async ({ page }) => {
  await page.emulateMedia({ colorScheme: 'light' })
  // Every page loads the flags; scenarios that need one override this default.
  await page.route('**/api/features', route => route.fulfill({ json: {} }))
})

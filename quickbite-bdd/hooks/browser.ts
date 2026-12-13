import { Before } from '../common/fixtures'

Before(async ({ page }) => {
  await page.emulateMedia({ colorScheme: 'light' })
})

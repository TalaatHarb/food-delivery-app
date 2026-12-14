import { Then, When } from '../common/fixtures'
import { LocalCatalogPage } from '../pages/LocalCatalogPage'

When('I search the local catalog for {string}', async ({ page }, query: string) => {
  await new LocalCatalogPage(page).search(query)
})
When('I open the local sample restaurant', async ({ page }) => {
  await new LocalCatalogPage(page).openRestaurant()
})
Then('I see its sample menu and stored images', async ({ page }) => {
  await new LocalCatalogPage(page).checkRestaurant()
})

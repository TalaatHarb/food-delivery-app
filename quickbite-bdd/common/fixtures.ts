import { createBdd, test as base } from 'playwright-bdd'
import { AppPage } from '../pages/AppPage'
import { ComponentsPage } from '../pages/ComponentsPage'

type Fixtures = {
  appPage: AppPage
  componentsPage: ComponentsPage
}

export const test = base.extend<Fixtures>({
  appPage: async ({ page }, use) => {
    await use(new AppPage(page))
  },
  componentsPage: async ({ page }, use) => {
    await use(new ComponentsPage(page))
  },
})

export const { Given, When, Then, Before } = createBdd(test)

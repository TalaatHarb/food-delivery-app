import { createBdd, test as base } from 'playwright-bdd'
import { AdminConfigPage } from '../pages/AdminConfigPage'
import { AppPage } from '../pages/AppPage'
import { AssistantChatPage } from '../pages/AssistantChatPage'
import { ComponentsPage } from '../pages/ComponentsPage'
import { DeliveryTrackingPage } from '../pages/DeliveryTrackingPage'

type Fixtures = {
  adminConfigPage: AdminConfigPage
  appPage: AppPage
  assistantChatPage: AssistantChatPage
  componentsPage: ComponentsPage
  deliveryTrackingPage: DeliveryTrackingPage
}

export const test = base.extend<Fixtures>({
  adminConfigPage: async ({ page }, use) => {
    await use(new AdminConfigPage(page))
  },
  appPage: async ({ page }, use) => {
    await use(new AppPage(page))
  },
  assistantChatPage: async ({ page }, use) => {
    await use(new AssistantChatPage(page))
  },
  componentsPage: async ({ page }, use) => {
    await use(new ComponentsPage(page))
  },
  deliveryTrackingPage: async ({ page }, use) => {
    await use(new DeliveryTrackingPage(page))
  },
})

export const { Given, When, Then, Before } = createBdd(test)

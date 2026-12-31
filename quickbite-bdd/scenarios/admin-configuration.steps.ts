import { Given, When, Then } from '../common/fixtures'

Given('I am an administrator with the AI assistant feature off', async ({ adminConfigPage }) => {
  await adminConfigPage.installSession(true)
})
Given('I am a signed-in customer', async ({ adminConfigPage }) => {
  await adminConfigPage.installSession(false)
})
When('I open the feature flags page', async ({ adminConfigPage }) => {
  await adminConfigPage.openFlags()
})
When('I open the AI assistant settings page', async ({ adminConfigPage }) => {
  await adminConfigPage.openAssistant()
})
When('I turn on the {word} feature', async ({ adminConfigPage }, flag: string) => {
  await adminConfigPage.turnOn(flag)
})
When('I change the assistant model name to {string}', async ({ adminConfigPage }, name: string) => {
  await adminConfigPage.changeModel(name)
})
When('I save the assistant settings', async ({ adminConfigPage }) => {
  await adminConfigPage.save()
})
Then('the {word} feature is on', async ({ adminConfigPage }, flag: string) => {
  await adminConfigPage.expectOn(flag)
})
Then('the assistant settings are saved with model {string}', async ({ adminConfigPage }, name: string) => {
  await adminConfigPage.expectSaved(name)
})

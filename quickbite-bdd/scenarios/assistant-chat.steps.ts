import { Given, Then, When } from '../common/fixtures'

Given('the AI assistant feature is {word}', async ({ assistantChatPage }, state: string) => {
  await assistantChatPage.install(state === 'on')
})
Given('I am signed in with a saved assistant conversation', async ({ assistantChatPage }) => {
  await assistantChatPage.installSavedConversation()
})
Given('the assistant guardrails stop my message', async ({ assistantChatPage }) => {
  await assistantChatPage.rejectMessages(400, { detail: 'The message was not sent', flagged: true })
})
Given('the assistant service is unavailable', async ({ assistantChatPage }) => {
  await assistantChatPage.rejectMessages(503, {})
})
Given('the assistant looks up my orders before replying', async ({ assistantChatPage }) => {
  await assistantChatPage.holdReplyDuringOrderLookup()
})
When('the assistant finishes looking up my orders', async ({ assistantChatPage }) => {
  await assistantChatPage.finishOrderLookup()
})
Then('I see that the assistant is checking my orders', async ({ assistantChatPage }) => {
  await assistantChatPage.expectOrderLookupStatus()
})
Then('I see the reply without the lookup status', async ({ assistantChatPage }) => {
  await assistantChatPage.expectReplyAfterOrderLookup()
})
Given('the assistant proposes adding 2 Margherita Pizzas to my cart', async ({ assistantChatPage }) => {
  await assistantChatPage.proposeCartItem()
})
Given('my cart has a dish from another restaurant', async ({ assistantChatPage }) => {
  await assistantChatPage.seedOtherCart()
})
When('I confirm the proposed dish', async ({ assistantChatPage }) => {
  await assistantChatPage.confirmProposal()
})
Then('nothing is in my cart yet', async ({ assistantChatPage }) => {
  await assistantChatPage.expectCartCount(0)
})
Then(/^my cart has (\d+) items?$/, async ({ assistantChatPage }, count: string) => {
  await assistantChatPage.expectCartCount(Number(count))
})
Then('I am told that my cart belongs to another restaurant', async ({ assistantChatPage }) => {
  await assistantChatPage.expectOtherRestaurantNotice()
})

When('I open QuickBite', async ({ assistantChatPage }) => {
  await assistantChatPage.openApp()
})
When('I open the assistant', async ({ assistantChatPage }) => {
  await assistantChatPage.openAssistant()
})
When('I ask the assistant {string}', async ({ assistantChatPage }, text: string) => {
  await assistantChatPage.ask(text)
})
When('I load older messages', async ({ assistantChatPage }) => {
  await assistantChatPage.loadOlder()
})
When('I press Escape', async ({ assistantChatPage }) => {
  await assistantChatPage.page.keyboard.press('Escape')
})
Then('the assistant button is not shown', async ({ assistantChatPage }) => {
  await assistantChatPage.expectHidden()
})
Then('I am told that my conversation is not saved', async ({ assistantChatPage }) => {
  await assistantChatPage.expectGuestNotice()
})
Then('the assistant replies with formatted text', async ({ assistantChatPage }) => {
  await assistantChatPage.expectFormattedReply()
})
Then('the assistant receives the whole guest conversation', async ({ assistantChatPage }) => {
  await assistantChatPage.expectSubmitted(['What is koshary?', 'Koshary is **Egyptian**.', 'Is it spicy?'])
})
Then('I see my latest saved messages', async ({ assistantChatPage }) => {
  await assistantChatPage.expectLatestSaved()
})
Then('I see my first saved message', async ({ assistantChatPage }) => {
  await assistantChatPage.expectFirstSaved()
})
Then('the assistant receives only my new message', async ({ assistantChatPage }) => {
  await assistantChatPage.expectSubmitted(['What is koshary?'])
})
Then('my message is marked as not sent to the assistant', async ({ assistantChatPage }) => {
  await assistantChatPage.expectFlagged()
})
Then('I see an assistant error and my message is ready to send again', async ({ assistantChatPage }) => {
  await assistantChatPage.expectRetryable('What is koshary?')
})
Then('the message field has focus and the window fits the screen', async ({ assistantChatPage }) => {
  await assistantChatPage.expectFocusedAndFitting()
})
Then('the assistant is closed and its button has focus', async ({ assistantChatPage }) => {
  await assistantChatPage.expectClosed()
})

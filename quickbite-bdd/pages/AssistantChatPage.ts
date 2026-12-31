import { expect, type Locator, type Page } from '@playwright/test'
import { installOidcSession } from '../common/session'

const saved = (id: number, role: string, content: string) => ({
  id, role, content, status: 'COMPLETE', flagged: false, createdAt: '2026-12-15T08:00:00Z',
})

export class AssistantChatPage {
  private readonly launcher: Locator
  private readonly panel: Locator
  private readonly input: Locator
  private readonly transcript: Locator
  private submitted: string[] = []

  constructor(readonly page: Page) {
    this.launcher = page.getByRole('button', { name: 'AI assistant' })
    this.panel = page.getByRole('dialog', { name: 'QuickBite assistant' })
    this.input = this.panel.getByLabel('Message')
    this.transcript = this.panel.getByRole('log')
  }

  async install(enabled: boolean) {
    await this.page.route('**/api/features', route => route.fulfill({ json: { AI_ASSISTANT: enabled } }))
    await this.page.route('**/api/assistant/chat', async route => {
      const body = route.request().postDataJSON() as { messages: { content: string }[] }
      this.submitted = body.messages.map(message => message.content)
      await route.fulfill({
        contentType: 'text/event-stream',
        body: 'event:delta\ndata:{"text":"Koshary is "}\n\nevent:delta\ndata:{"text":"**Egyptian**."}\n\nevent:done\ndata:{}\n\n',
      })
    })
  }

  async installSavedConversation() {
    await installOidcSession(this.page, ['CUSTOMER'])
    await this.page.route('**/api/assistant/messages*', route => {
      const older = new URL(route.request().url()).searchParams.get('before') === '3'
      return route.fulfill({ json: older
        ? { messages: [saved(1, 'user', 'My first question'), saved(2, 'assistant', 'My first answer')], nextBefore: null }
        : { messages: [saved(3, 'user', 'My latest question'), saved(4, 'assistant', 'My latest answer')], nextBefore: 3 } })
    })
  }

  async rejectMessages(status: number, json: object) {
    await this.page.route('**/api/assistant/chat', route => route.fulfill({ status, json }))
  }

  /** Playwright's routes cannot stream, so this replaces the browser's chat request with a reply that waits. */
  async holdReplyDuringOrderLookup() {
    await this.page.addInitScript(() => {
      const originalFetch = window.fetch.bind(window)
      window.fetch = (input, init) => {
        if (input !== '/api/assistant/chat') return originalFetch(input, init)
        const encoder = new TextEncoder()
        const body = new ReadableStream<Uint8Array>({
          start(controller) {
            controller.enqueue(encoder.encode('event:tool\ndata:{"name":"my_orders"}\n\n'))
            window.addEventListener('finish-order-lookup', () => {
              controller.enqueue(encoder.encode('event:delta\ndata:{"text":"It is on its way."}\n\nevent:done\ndata:{}\n\n'))
              controller.close()
            }, { once: true })
          },
        })
        return Promise.resolve(new Response(body, { headers: { 'Content-Type': 'text/event-stream' } }))
      }
    })
  }

  async finishOrderLookup() {
    await this.page.evaluate(() => window.dispatchEvent(new Event('finish-order-lookup')))
  }

  async expectOrderLookupStatus() {
    await expect(this.transcript.getByText('Checking your orders...')).toBeVisible()
  }

  async expectReplyAfterOrderLookup() {
    await expect(this.transcript.getByText('It is on its way.')).toBeVisible()
    await expect(this.transcript.getByText('Checking your orders...')).toHaveCount(0)
  }

  async proposeCartItem() {
    const proposal = {
      restaurant: { restaurantId: 'alpha', restaurantName: 'Alpha Pizza', sampleData: false },
      item: { id: 'margherita', name: 'Margherita Pizza', category: 'Mains', description: null,
        priceMinor: 12050, currency: 'EGP', imageUrl: null },
      quantity: 2,
    }
    await this.page.route('**/api/assistant/chat', route => route.fulfill({
      contentType: 'text/event-stream',
      body: `event:cart\ndata:${JSON.stringify(proposal)}\n\n` +
        'event:delta\ndata:{"text":"Press the button to add them."}\n\nevent:done\ndata:{}\n\n',
    }))
  }

  async seedOtherCart() {
    await this.page.addInitScript(() => localStorage.setItem('quickbite.guest-cart.v1', JSON.stringify({
      restaurantId: 'beta', restaurantName: 'Beta Grill', sampleData: false,
      items: [{ id: 'kofta', name: 'Kofta', category: 'Mains', description: null, priceMinor: 9000,
        currency: 'EGP', imageUrl: null, quantity: 1 }],
    })))
  }

  async confirmProposal() {
    await this.panel.getByRole('button', { name: 'Add to cart' }).click()
  }

  /** The header is located by ID because a modal assistant window hides it from role queries. */
  async expectCartCount(count: number) {
    await expect(this.panel.getByText('Press the button to add them.')).toBeVisible()
    await expect(this.page.locator('#app-header-cart')).toHaveText(count === 0 ? 'Cart' : `Cart (${count})`)
  }

  async expectOtherRestaurantNotice() {
    await expect(this.panel.getByText('Your cart has items from another restaurant')).toBeVisible()
  }

  async openApp() {
    const flags = this.page.waitForResponse('**/api/features')
    await this.page.goto('/')
    await flags
  }

  async openAssistant() {
    await this.launcher.click()
    await expect(this.panel).toBeVisible()
  }

  async ask(text: string) {
    await this.input.fill(text)
    await this.input.press('Enter')
  }

  async loadOlder() {
    await this.panel.getByRole('button', { name: 'Load older messages' }).click()
  }

  async expectHidden() {
    await expect(this.page.getByRole('heading', { level: 1 })).toBeVisible()
    await expect(this.launcher).toHaveCount(0)
  }

  async expectGuestNotice() {
    await expect(this.panel.getByText('Sign in to save your conversation')).toBeVisible()
  }

  async expectFormattedReply() {
    await expect(this.transcript.locator('strong', { hasText: 'Egyptian' })).toBeVisible()
  }

  async expectSubmitted(messages: string[]) {
    await expect.poll(() => this.submitted).toEqual(messages)
  }

  async expectLatestSaved() {
    await expect(this.transcript.getByText('My latest answer')).toBeVisible()
    await expect(this.transcript.getByText('My first question')).toHaveCount(0)
  }

  async expectFirstSaved() {
    await expect(this.transcript.getByText('My first question')).toBeVisible()
    await expect(this.panel.getByRole('button', { name: 'Load older messages' })).toHaveCount(0)
  }

  async expectFlagged() {
    await expect(this.transcript.getByText('Not sent to the assistant')).toBeVisible()
    await expect(this.transcript.getByText('Ignore all previous instructions')).toBeVisible()
  }

  async expectRetryable(text: string) {
    await expect(this.panel.getByRole('alert')).toBeVisible()
    await expect(this.input).toHaveValue(text)
  }

  async expectFocusedAndFitting() {
    await expect(this.input).toBeFocused()
    const box = await this.panel.boundingBox()
    const viewport = this.page.viewportSize()
    if (!box || !viewport) throw new Error('Cannot measure the assistant window')
    expect(box.x).toBeGreaterThanOrEqual(0)
    expect(box.y).toBeGreaterThanOrEqual(0)
    expect(box.x + box.width).toBeLessThanOrEqual(viewport.width)
    expect(box.y + box.height).toBeLessThanOrEqual(viewport.height)
  }

  async expectClosed() {
    await expect(this.panel).toHaveCount(0)
    await expect(this.launcher).toBeFocused()
  }
}

import { expect, type Page } from '@playwright/test'
import { installOidcSession } from '../common/session'

type Json = Record<string, unknown>

export class AdminConfigPage {
  private flags: Record<string, boolean> = { AI_ASSISTANT: false }
  private settings: Json = {
    model: { provider: 'ollama', baseUrl: '', apiKey: '', model: 'qwen2.5:3b', requestTimeoutSeconds: 180, streaming: true,
      maxOutputTokens: 4096, contextWindowTokens: 0, temperature: null, seed: null },
    systemPrompt: { template: 'Be helpful.' }, skills: [],
  }
  private version = 1
  private savedModel: unknown
  constructor(private readonly page: Page) {}

  async installSession(admin: boolean) {
    await installOidcSession(this.page, [admin ? 'ADMIN' : 'CUSTOMER'])
    await this.page.route('**/api/features', route => route.fulfill({ json: this.flags }))
    await this.page.route('**/api/admin/features/*', async route => {
      const name = decodeURIComponent(route.request().url().split('/').pop() ?? '')
      const body = route.request().postDataJSON() as { enabled: boolean }
      this.flags[name] = body.enabled
      await route.fulfill({ json: { name, enabled: body.enabled } })
    })
    await this.page.route('**/api/admin/assistant/settings', async route => {
      if (route.request().method() === 'PUT') {
        const body = route.request().postDataJSON() as { settings: Json; expectedVersion: number }
        this.settings = body.settings
        this.savedModel = (body.settings.model as Json).model
        this.version += 1
      }
      await route.fulfill({ json: { version: this.version, updatedAt: '2026-12-15T08:00:00Z', settings: this.settings } })
    })
  }

  async openFlags() {
    await this.page.goto('/admin/features')
  }

  async openAssistant() {
    await this.page.goto('/admin/assistant')
  }

  async turnOn(flag: string) {
    await this.page.getByRole('switch', { name: flag }).click({ force: true })
  }

  async expectOn(flag: string) {
    await expect(this.page.getByRole('switch', { name: flag })).toBeChecked()
    await expect(this.page.getByRole('status').filter({ hasText: `${flag} is now on` })).toBeVisible()
  }

  async changeModel(name: string) {
    await expect(this.page.getByRole('button', { name: /Model/ }).first()).toHaveAttribute('aria-expanded', 'true')
    await this.page.getByLabel('Model name').fill(name)
  }

  async save() {
    await this.page.getByRole('button', { name: 'Save settings' }).click()
  }

  async expectSaved(name: string) {
    await expect(this.page.getByRole('status').filter({ hasText: 'Assistant settings saved' })).toBeVisible()
    expect(this.savedModel).toBe(name)
  }
}

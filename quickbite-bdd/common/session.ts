import type { Page } from '@playwright/test'

/** Stores an unsigned test session; every API it is used with must be mocked. */
export async function installOidcSession(page: Page, roles: string[]) {
  const token = `test.${Buffer.from(JSON.stringify({ realm_access: { roles } })).toString('base64url')}.signature`
  await page.addInitScript(token => {
    sessionStorage.setItem('oidc.user:https://quickbite-uaa.talaatharb.net/realms/quickbite:quickbite-web', JSON.stringify({
      access_token: token, token_type: 'Bearer', expires_at: Math.floor(Date.now() / 1000) + 3600,
      profile: { sub: 'test-user', name: 'Test User' },
    }))
  }, token)
}

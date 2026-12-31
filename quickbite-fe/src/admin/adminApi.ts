export function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

export async function adminRequest(url: string, token: string | null, init?: RequestInit): Promise<unknown> {
  const response = await fetch(url, {
    ...init,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(init?.body ? { 'Content-Type': 'application/json' } : {}),
    },
  })
  if (!response.ok) {
    if (response.status === 401) throw new Error('Your session expired. Sign in again.')
    if (response.status === 403) throw new Error('Your account does not have administrator permission.')
    const body: unknown = await response.json().catch(() => null)
    throw new Error(isRecord(body) && typeof body.detail === 'string' ? body.detail
      : `The service is unavailable (${response.status}). Please try again.`)
  }
  return response.json()
}

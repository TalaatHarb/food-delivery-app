import { isCartItem, type Cart } from '../cart/CartContext'
import type { MenuItem } from '../components/RestaurantMenu'

export type ChatRole = 'user' | 'assistant'

export type SavedMessage = {
  id: number
  role: ChatRole
  content: string
  status: string
  flagged: boolean
  createdAt: string
}

/** A dish the assistant offers to add; nothing is in the cart until the user confirms. */
export type CartProposal = { restaurant: Omit<Cart, 'items'>, item: MenuItem, quantity: number }

export type ReplyEvent = { kind: 'text', text: string } | { kind: 'tool', name: string } |
  { kind: 'cart', proposal: CartProposal }

export type HistoryPage = { messages: SavedMessage[], nextBefore: number | null }

/** The server refused the request before starting a reply. */
export class RejectedError extends Error {
  readonly flagged: boolean

  constructor(message: string, flagged: boolean) {
    super(message)
    this.flagged = flagged
  }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function isSavedMessage(value: unknown): value is SavedMessage {
  return isRecord(value) && typeof value.id === 'number' && (value.role === 'user' || value.role === 'assistant') &&
    typeof value.content === 'string' && typeof value.status === 'string' &&
    typeof value.flagged === 'boolean' && typeof value.createdAt === 'string'
}

function isCartProposal(value: unknown): value is CartProposal {
  if (!isRecord(value) || !isRecord(value.restaurant) || !isRecord(value.item)) return false
  const { restaurantId, restaurantName, sampleData } = value.restaurant
  return typeof restaurantId === 'string' && typeof restaurantName === 'string' && typeof sampleData === 'boolean' &&
    isCartItem({ ...value.item, quantity: value.quantity })
}

async function rejection(response: Response) {
  if (response.status === 401) return new RejectedError('Your session expired. Sign in again.', false)
  const body: unknown = await response.json().catch(() => null)
  const detail = isRecord(body) && typeof body.detail === 'string' ? body.detail
    : 'The assistant is unavailable right now. Please try again.'
  return new RejectedError(detail, isRecord(body) && body.flagged === true)
}

export async function fetchHistory(token: string, before: number | null, signal: AbortSignal): Promise<HistoryPage> {
  const params = new URLSearchParams({ size: '30' })
  if (before !== null) params.set('before', String(before))
  const response = await fetch(`/api/assistant/messages?${params}`, {
    headers: { Authorization: `Bearer ${token}` }, signal,
  })
  if (!response.ok) throw await rejection(response)
  const value: unknown = await response.json()
  if (!isRecord(value) || !Array.isArray(value.messages) || !value.messages.every(isSavedMessage) ||
    (value.nextBefore !== null && typeof value.nextBefore !== 'number')) {
    throw new Error('The server returned an invalid conversation')
  }
  return { messages: value.messages, nextBefore: value.nextBefore }
}

async function* readEvents(body: ReadableStream<Uint8Array>) {
  const reader = body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let event = 'message'
  let data: string[] = []
  try {
    while (true) {
      const { done, value } = await reader.read()
      if (done) return
      buffer += decoder.decode(value, { stream: true })
      const lines = buffer.split(/\r?\n/)
      buffer = lines.pop() ?? ''
      for (const line of lines) {
        if (line === '') {
          if (data.length > 0) yield { event, data: data.join('\n') }
          event = 'message'
          data = []
        } else if (line.startsWith('event:')) event = line.slice(6).trim()
        else if (line.startsWith('data:')) data.push(line.slice(5).replace(/^ /, ''))
      }
    }
  } finally {
    await reader.cancel().catch(() => undefined)
  }
}

/** Yields the reply's text and the tools it uses as they arrive. Returns only when the server confirmed that the reply is complete. */
export async function* streamReply(
  token: string | null, messages: { role: ChatRole, content: string }[], signal: AbortSignal,
): AsyncGenerator<ReplyEvent, void, void> {
  const response = await fetch('/api/assistant/chat', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream, application/problem+json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify({ messages }),
    signal,
  })
  if (!response.ok) throw await rejection(response)
  if (!response.body) throw new Error('The assistant sent no reply. Please try again.')
  for await (const { event, data } of readEvents(response.body)) {
    if (event === 'done') return
    const value: unknown = JSON.parse(data)
    if (event === 'error') {
      throw new Error(isRecord(value) && typeof value.message === 'string' ? value.message : 'The reply failed.')
    }
    if (event === 'delta' && isRecord(value) && typeof value.text === 'string') yield { kind: 'text', text: value.text }
    if (event === 'tool' && isRecord(value) && typeof value.name === 'string') yield { kind: 'tool', name: value.name }
    if (event === 'cart' && isCartProposal(value)) yield { kind: 'cart', proposal: value }
  }
  throw new Error('The connection was lost before the reply finished.')
}

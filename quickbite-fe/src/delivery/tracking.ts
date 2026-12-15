export const deliveryStatuses = [
  'AWAITING_RESTAURANT', 'CONFIRMED', 'PREPARING', 'READY_FOR_PICKUP', 'OUT_FOR_DELIVERY', 'DELIVERED',
] as const

export type DeliveryStatus = typeof deliveryStatuses[number]
export type DriverLocation = { latitude: number; longitude: number; updatedAt: string }
export type Tracking = {
  orderId: string
  sampleData: boolean
  status: DeliveryStatus | null
  nextStatus: DeliveryStatus | null
  driverName: string | null
  location: DriverLocation | null
  updatedAt: string
  version: number
}

const labels: Record<DeliveryStatus, string> = {
  AWAITING_RESTAURANT: 'Placed',
  CONFIRMED: 'Confirmed',
  PREPARING: 'Preparing',
  READY_FOR_PICKUP: 'Ready for pickup',
  OUT_FOR_DELIVERY: 'Out for delivery',
  DELIVERED: 'Delivered',
}

export function statusLabel(status: string | null) {
  if (status === null || status === 'NOT_STARTED') return 'Not started'
  return isStatus(status) ? labels[status] : status
}

export function orderStatusLabel(status: string) {
  return status === 'DEMO_ONLY' ? 'Demo only — not sent for fulfillment' : statusLabel(status)
}

export function stepSummary(tracking: Tracking) {
  if (tracking.status === null) return 'Not started'
  return `Step ${deliveryStatuses.indexOf(tracking.status) + 1} of ${deliveryStatuses.length}: ${statusLabel(tracking.status)}`
}

function isStatus(value: unknown): value is DeliveryStatus {
  return deliveryStatuses.some(status => status === value)
}

export function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

const isDate = (value: unknown) => typeof value === 'string' && Number.isFinite(Date.parse(value))

export function isTracking(value: unknown): value is Tracking {
  if (!isRecord(value)) return false
  const location = value.location
  return typeof value.orderId === 'string' && typeof value.sampleData === 'boolean' &&
    (value.status === null || isStatus(value.status)) &&
    (value.nextStatus === null || isStatus(value.nextStatus)) &&
    (value.driverName === null || typeof value.driverName === 'string') &&
    isDate(value.updatedAt) && Number.isSafeInteger(value.version) && Number(value.version) >= 0 &&
    (location === null || (isRecord(location) &&
      typeof location.latitude === 'number' && Number.isFinite(location.latitude) && Math.abs(location.latitude) <= 90 &&
      typeof location.longitude === 'number' && Number.isFinite(location.longitude) && Math.abs(location.longitude) <= 180 &&
      isDate(location.updatedAt)))
}

export async function deliveryRequest(url: string, token: string, init?: RequestInit): Promise<unknown> {
  const response = await fetch(url, {
    ...init,
    headers: { Authorization: `Bearer ${token}`, ...(init?.body ? { 'Content-Type': 'application/json' } : {}) },
  })
  if (!response.ok) {
    if (response.status === 401) throw new Error('Your session expired. Sign in again.')
    if (response.status === 403) throw new Error('Your account does not have permission to access this delivery.')
    if (response.status === 404) throw new Error('Order not found.')
    const body: unknown = await response.json().catch(() => null)
    throw new Error(isRecord(body) && typeof body.detail === 'string' ? body.detail
      : `Delivery service unavailable (${response.status}). Please try again.`)
  }
  return response.json()
}

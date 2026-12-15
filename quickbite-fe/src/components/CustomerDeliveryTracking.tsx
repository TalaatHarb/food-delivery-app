import { useEffect, useState } from 'react'
import { DeliveryProgress } from './DeliveryProgress'
import { UiAlert, UiButton, UiStack, UiText } from './ui'
import { useElementId } from './useElementId'
import { deliveryRequest, isTracking, type Tracking } from '../delivery/tracking'

export function CustomerDeliveryTracking({ id: providedId, orderId, token }: {
  id?: string; orderId: string; token: string
}) {
  const id = useElementId(providedId)
  const [tracking, setTracking] = useState<Tracking | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [retry, setRetry] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    let timer: ReturnType<typeof setTimeout> | undefined
    async function refresh() {
      let completed = false
      try {
        const value = await deliveryRequest(`/api/orders/${encodeURIComponent(orderId)}/tracking`, token,
          { signal: controller.signal })
        if (!isTracking(value) || value.orderId !== orderId) throw new Error('The server returned invalid delivery tracking')
        if (controller.signal.aborted) return
        setTracking(value)
        setError(null)
        completed = value.status === 'DELIVERED'
      } catch (reason) {
        if (controller.signal.aborted) return
        console.error('Unable to refresh delivery tracking', reason)
        setError(reason instanceof Error ? reason.message : 'Unable to refresh delivery tracking')
      }
      if (!controller.signal.aborted && !completed) timer = setTimeout(() => void refresh(), 5000)
    }
    void refresh()
    return () => { controller.abort(); clearTimeout(timer) }
  }, [orderId, token, retry])

  return <UiStack id={`${id}-panel`} gap="md">
    {error && <UiAlert color="red" role="alert" title="Unable to refresh tracking">
      {error} {tracking && 'The last recorded delivery is shown below and may be out of date.'}
      <UiButton id={`${id}-retry`} type="button" variant="light" onClick={() => setRetry(value => value + 1)}>
        Retry tracking
      </UiButton>
    </UiAlert>}
    {tracking ? <>
      <DeliveryProgress id={id} tracking={tracking} />
      {tracking.status !== 'DELIVERED' && <UiText size="sm">Checks for updates every 5 seconds.</UiText>}
    </> : !error && <p role="status">Loading delivery tracking...</p>}
  </UiStack>
}

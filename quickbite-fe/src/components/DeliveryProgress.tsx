import { lazy, Suspense, useState } from 'react'
import { UiAlert, UiButton, UiStack, UiText, UiTitle } from './ui'
import { useElementId } from './useElementId'
import { DeliveryStepper } from './DeliveryStepper'
import { statusLabel, stepSummary, type DeliveryStatus, type Tracking } from '../delivery/tracking'

const DeliveryMap = lazy(() => import('./DeliveryMap'))

const customerDescriptions: Record<DeliveryStatus, string> = {
  AWAITING_RESTAURANT: 'Waiting for the restaurant to accept your order.',
  CONFIRMED: 'The restaurant accepted your order.',
  PREPARING: 'The kitchen is preparing your food.',
  READY_FOR_PICKUP: 'Your order is packed and waiting for the driver.',
  OUT_FOR_DELIVERY: 'Your driver is on the way.',
  DELIVERED: 'Your order was delivered. Enjoy your meal!',
}

export function DeliveryProgress({ id: providedId, tracking, showStages = true }: {
  id?: string; tracking: Tracking; showStages?: boolean
}) {
  const id = useElementId(providedId)
  const [showMap, setShowMap] = useState(false)

  return <section id={id} className="delivery-progress" aria-labelledby={`${id}-heading`}>
    <UiStack gap="md">
      <UiTitle id={`${id}-heading`} order={2} size="h3">Delivery tracking</UiTitle>
      {tracking.sampleData && <UiAlert color="blue" title="Simulated delivery">
        Demo progress and driver locations are for testing only. No restaurant or driver will fulfill this order.
      </UiAlert>}
      <div className="delivery-status-summary">
        <UiText id={`${id}-status`} fw={700} role="status" aria-atomic="true">
          Delivery status: {statusLabel(tracking.status)}
        </UiText>
        {showStages && tracking.status && <UiText size="sm" className="delivery-status-detail">
          {stepSummary(tracking)}. {customerDescriptions[tracking.status]}
        </UiText>}
      </div>
      {showStages && <DeliveryStepper id={`${id}-steps`} tracking={tracking}
        label={tracking.sampleData ? 'Simulated delivery stages' : 'Delivery stages'} />}
      <UiText>Driver: {tracking.driverName ?? 'Not assigned yet'}</UiText>
      <UiText size="sm">Delivery last updated: {new Date(tracking.updatedAt).toLocaleString()}</UiText>
      {tracking.location ? <>
        <UiText id={`${id}-location`}>
          Driver coordinates: {tracking.location.latitude.toFixed(5)}, {tracking.location.longitude.toFixed(5)}
        </UiText>
        <UiText size="sm">Location recorded: {new Date(tracking.location.updatedAt).toLocaleString()}.
          {' '}This is the last recorded location, not continuous GPS.</UiText>
        {!showMap ? <>
          <UiText size="sm">Showing the map contacts OpenStreetMap to load tiles for this area.
            Names, addresses and authentication tokens are not sent.</UiText>
          <UiButton id={`${id}-show-map`} type="button" variant="light" onClick={() => setShowMap(true)}>Show driver map</UiButton>
        </> : <Suspense fallback={<p role="status">Loading map...</p>}>
          <DeliveryMap id={`${id}-map`} location={tracking.location} />
          <UiText size="sm">If map tiles are unavailable, use the coordinates above. No route or arrival estimate is calculated.</UiText>
        </Suspense>}
      </> : <UiText>{tracking.sampleData
        ? 'No demo driver location has been recorded yet.'
        : 'Driver GPS tracking is not connected yet. Delivery status updates are available here.'}</UiText>}
    </UiStack>
  </section>
}

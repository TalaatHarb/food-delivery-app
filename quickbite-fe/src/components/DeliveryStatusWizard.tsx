import { UiButton, UiText, UiTitle } from './ui'
import { useElementId } from './useElementId'
import { deliveryStatuses, statusLabel, type DeliveryStatus, type Tracking } from '../delivery/tracking'

const stepDescriptions: Record<DeliveryStatus, string> = {
  AWAITING_RESTAURANT: 'The order is placed and waiting for the restaurant.',
  CONFIRMED: 'The restaurant has accepted the order.',
  PREPARING: 'The kitchen is preparing the order.',
  READY_FOR_PICKUP: 'The order is packed and waiting for the driver.',
  OUT_FOR_DELIVERY: 'The assigned driver has collected the order.',
  DELIVERED: 'The order reached the customer. This final step completes the delivery.',
}

type StepState = 'complete' | 'current' | 'upcoming'

export function DeliveryStatusWizard({ id: providedId, tracking, busy, disabled, onAdvance }: {
  id?: string
  tracking: Tracking
  busy: boolean
  disabled: boolean
  onAdvance: (status: DeliveryStatus) => void
}) {
  const id = useElementId(providedId)
  const total = deliveryStatuses.length
  const currentIndex = tracking.status === null ? -1 : deliveryStatuses.indexOf(tracking.status)
  const finished = tracking.status === 'DELIVERED'
  const next = tracking.nextStatus
  const needsDriver = next === 'OUT_FOR_DELIVERY' && tracking.driverName === null

  function stateOf(index: number): StepState {
    if (index < currentIndex || (finished && index === currentIndex)) return 'complete'
    return index === currentIndex ? 'current' : 'upcoming'
  }

  return <section id={id} className="status-wizard" aria-labelledby={`${id}-heading`}>
    <UiTitle id={`${id}-heading`} order={3} size="h4">Delivery status wizard</UiTitle>
    <UiText id={`${id}-summary`} fw={700}>
      {currentIndex < 0 ? 'Not started' : `Step ${currentIndex + 1} of ${total}: ${statusLabel(tracking.status)}`}
    </UiText>
    <ol className="status-wizard-steps" aria-label="Delivery status steps">
      {deliveryStatuses.map((status, index) => {
        const state = stateOf(index)
        return <li key={status} className="status-wizard-step" data-state={state}
          data-next={status === next ? 'true' : undefined}
          aria-current={index === currentIndex ? 'step' : undefined}>
          <span className="status-wizard-marker" aria-hidden="true">{state === 'complete' ? '✓' : index + 1}</span>
          <span className="status-wizard-label">{statusLabel(status)}</span>
          <span className="status-wizard-state">
            {state === 'complete' ? 'Completed' : state === 'current' ? 'Current step'
              : status === next ? 'Up next' : 'Upcoming'}
          </span>
        </li>
      })}
    </ol>
    <div className="status-wizard-panel">
      {next ? <>
        <UiText fw={700}>Next step: {statusLabel(next)}</UiText>
        <UiText size="sm">{stepDescriptions[next]} Steps move forward one at a time and cannot be undone.</UiText>
        {needsDriver && <UiText id={`${id}-requirement`} size="sm" className="status-wizard-requirement">
          Assign a driver before marking out for delivery.
        </UiText>}
        <div className="status-wizard-actions">
          <UiButton id={`${id}-advance`} type="button" disabled={disabled || busy || needsDriver} loading={busy}
            aria-describedby={needsDriver ? `${id}-requirement` : undefined}
            onClick={() => onAdvance(next)}>
            {tracking.status === null ? 'Start simulation' : `Mark ${statusLabel(next).toLowerCase()}`}
          </UiButton>
        </div>
      </> : <UiText fw={700}>Delivery complete. All {total} steps are finished.</UiText>}
    </div>
  </section>
}

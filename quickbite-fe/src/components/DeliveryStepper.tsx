import { deliveryStatuses, statusLabel, type Tracking } from '../delivery/tracking'

type StepState = 'complete' | 'current' | 'upcoming'

/** Read-only progress steps shared by the customer tracking view and the admin status wizard. */
export function DeliveryStepper({ id, tracking, label }: { id: string; tracking: Tracking; label: string }) {
  const currentIndex = tracking.status === null ? -1 : deliveryStatuses.indexOf(tracking.status)
  const finished = tracking.status === 'DELIVERED'
  const next = tracking.nextStatus

  function stateOf(index: number): StepState {
    if (index < currentIndex || (finished && index === currentIndex)) return 'complete'
    return index === currentIndex ? 'current' : 'upcoming'
  }

  return <div className="status-stepper">
    <ol id={id} className="status-wizard-steps" aria-label={label}>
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
  </div>
}

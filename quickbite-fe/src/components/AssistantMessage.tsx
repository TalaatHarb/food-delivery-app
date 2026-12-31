import Markdown, { type Components } from 'react-markdown'
import remarkGfm from 'remark-gfm'
import type { ChatEntry } from '../assistant/useAssistantChat'
import { AssistantCartProposal } from './AssistantCartProposal'
import { UiText } from './ui'
import { useElementId } from './useElementId'

const toolActivities = new Map([
  ['calculate', 'Calculating...'],
  ['current_time', 'Checking the time...'],
  ['my_orders', 'Checking your orders...'],
  ['restaurant_info', 'Looking up restaurants...'],
  ['delivery_options', 'Checking delivery options...'],
  ['add_to_cart', 'Checking the menu...'],
])

const timeFormat = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })

// Replies are untrusted: links and images are shown as text so they cannot lead anywhere or load anything.
const markdownComponents: Components = {
  a: ({ children }) => <span>{children}</span>,
  img: ({ alt }) => <span>{alt}</span>,
  h1: ({ children }) => <p><strong>{children}</strong></p>,
  h2: ({ children }) => <p><strong>{children}</strong></p>,
  h3: ({ children }) => <p><strong>{children}</strong></p>,
  h4: ({ children }) => <p><strong>{children}</strong></p>,
  h5: ({ children }) => <p><strong>{children}</strong></p>,
  h6: ({ children }) => <p><strong>{children}</strong></p>,
}

function formatTime(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '' : timeFormat.format(date)
}

export function AssistantMessage({ id: providedId, entry, onLeave }: {
  id?: string, entry: ChatEntry, onLeave?: () => void
}) {
  const id = useElementId(providedId)
  const fromUser = entry.role === 'user'
  const activity = entry.activeTool && (toolActivities.get(entry.activeTool) ?? 'Looking something up...')
  return (
    <div id={id} className={fromUser ? 'assistant-message assistant-message-user' : 'assistant-message'}>
      <UiText id={`${id}-author`} size="xs" c="dimmed">
        <strong>{fromUser ? 'You' : 'Assistant'}</strong>{' '}
        <time dateTime={entry.createdAt}>{formatTime(entry.createdAt)}</time>
      </UiText>
      <div className="assistant-message-body">
        {fromUser ? <p className="assistant-message-plain">{entry.content}</p>
          : entry.content
            ? <Markdown remarkPlugins={[remarkGfm]} components={markdownComponents}>{entry.content}</Markdown>
            : !activity && <p>Thinking...</p>}
        {activity && <p id={`${id}-activity`}>{activity}</p>}
      </div>
      {entry.cartProposals?.map(proposal => <AssistantCartProposal key={proposal.item.id}
        id={`${id}-cart-${proposal.item.id}`} proposal={proposal} onLeave={onLeave} />)}
      {entry.flagged && <UiText id={`${id}-flagged`} size="xs" className="assistant-message-note">
        Not sent to the assistant: blocked by a safety check.
      </UiText>}
      {entry.state === 'incomplete' && <UiText id={`${id}-incomplete`} size="xs" className="assistant-message-note">
        This reply is incomplete.
      </UiText>}
      {entry.state === 'failed' && <UiText id={`${id}-failed`} size="xs" className="assistant-message-note">
        This reply failed before it finished.
      </UiText>}
    </div>
  )
}

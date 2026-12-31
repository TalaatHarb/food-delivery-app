import { useEffect, useLayoutEffect, useRef, useState, type KeyboardEvent } from 'react'
import { useAssistantChat } from '../assistant/useAssistantChat'
import { AssistantMessage } from './AssistantMessage'
import { UiTextarea } from './form-controls'
import { UiActionIcon, UiAlert, UiButton, UiGroup, UiText, UiTitle } from './ui'
import { useElementId } from './useElementId'

const guestStarters = [
  'Which restaurants serve pizza?',
  'Which restaurants deliver to Maadi?',
  'Help me choose a cuisine for dinner',
]
const customerStarters = ['Where is my latest order?', ...guestStarters.slice(0, 2)]

type AssistantPanelProps = { id?: string, token: string | null, opened: boolean, onClose: () => void }

export function AssistantPanel({ id: providedId, token, opened, onClose }: AssistantPanelProps) {
  const id = useElementId(providedId)
  const starters = token === null ? guestStarters : customerStarters
  const chat = useAssistantChat(token)
  const [draft, setDraft] = useState('')
  const dialog = useRef<HTMLDialogElement>(null)
  const transcript = useRef<HTMLDivElement>(null)
  const input = useRef<HTMLTextAreaElement>(null)
  const followsEnd = useRef(true)
  const rendered = useRef<{ firstKey: string | undefined, height: number }>({ firstKey: undefined, height: 0 })
  const canSend = draft.trim() !== '' && !chat.sending && chat.historyState === 'ready'

  useEffect(() => {
    const element = dialog.current
    if (!element) return
    if (!opened) {
      if (element.open) element.close()
      return
    }
    if (!element.open) {
      // On small screens the window covers the page, so it is modal there to keep focus inside.
      if (window.matchMedia('(max-width: 36em)').matches) element.showModal()
      else element.show()
    }
    input.current?.focus()
    followsEnd.current = true
    if (transcript.current) transcript.current.scrollTop = transcript.current.scrollHeight
  }, [opened])

  useLayoutEffect(() => {
    const element = transcript.current
    if (!element) return
    const firstKey = chat.entries[0]?.key
    const previous = rendered.current
    const prepended = previous.firstKey !== undefined && firstKey !== previous.firstKey &&
      chat.entries.some(entry => entry.key === previous.firstKey)
    if (prepended) element.scrollTop += element.scrollHeight - previous.height
    else if (followsEnd.current) element.scrollTop = element.scrollHeight
    rendered.current = { firstKey, height: element.scrollHeight }
  }, [chat.entries])

  async function submit(text: string) {
    if (chat.sending || chat.historyState !== 'ready' || !text.trim()) return
    followsEnd.current = true
    setDraft('')
    input.current?.focus()
    if (!await chat.send(text.trim())) setDraft(current => current || text)
  }

  function handleInputKeys(event: KeyboardEvent<HTMLTextAreaElement>) {
    // Enter also confirms text composed with an input method; keyCode 229 covers Safari.
    if (event.key !== 'Enter' || event.shiftKey || event.nativeEvent.isComposing || event.keyCode === 229) return
    event.preventDefault()
    void submit(draft)
  }

  return (
    <dialog
      ref={dialog}
      id={id}
      className="assistant-panel"
      aria-labelledby={`${id}-title`}
      onClose={onClose}
      onKeyDown={event => {
        if (event.key !== 'Escape' || event.nativeEvent.isComposing) return
        event.preventDefault()
        onClose()
      }}
    >
      <header className="assistant-panel-header">
        <UiTitle id={`${id}-title`} order={2} size="h4">QuickBite assistant</UiTitle>
        <UiActionIcon id={`${id}-close`} type="button" variant="subtle" size="xl" aria-label="Close assistant"
          onClick={onClose}>
          <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" strokeWidth="2"
            strokeLinecap="round" aria-hidden="true">
            <path d="M6 6l12 12M18 6L6 18" />
          </svg>
        </UiActionIcon>
      </header>
      {token === null && <UiText id={`${id}-guest-notice`} size="sm" className="assistant-panel-notice">
        Sign in to save your conversation. Guest messages disappear when you reload the page.
      </UiText>}
      <div
        ref={transcript}
        id={`${id}-transcript`}
        className="assistant-transcript"
        role="log"
        aria-label="Conversation"
        aria-live={chat.announce ? 'polite' : 'off'}
        aria-busy={chat.sending || chat.loadingOlder || chat.historyState === 'loading'}
        tabIndex={0}
        onScroll={event => {
          const element = event.currentTarget
          followsEnd.current = element.scrollHeight - element.scrollTop - element.clientHeight < 48
        }}
      >
        {chat.historyState === 'loading' && <p role="status">Loading your conversation...</p>}
        {chat.hasOlder && <UiButton id={`${id}-older`} type="button" variant="light" className="assistant-older"
          disabled={chat.sending} loading={chat.loadingOlder} onClick={() => {
            // The button disappears after the last page; keep focus inside the window.
            transcript.current?.focus()
            void chat.loadOlder()
          }}>Load older messages</UiButton>}
        {chat.historyState === 'ready' && chat.entries.length === 0 && <div className="assistant-starters">
          <UiText id={`${id}-intro`}>Ask about restaurants, dishes, delivery{token !== null && ', your orders'} or meal ideas.</UiText>
          {starters.map((starter, index) => <UiButton key={starter} id={`${id}-starter-${index + 1}`} type="button"
            variant="light" onClick={() => void submit(starter)}>{starter}</UiButton>)}
        </div>}
        {chat.entries.map(entry => <AssistantMessage key={entry.key} id={`${id}-message-${entry.key}`} entry={entry}
          onLeave={onClose} />)}
      </div>
      {chat.error && <UiAlert id={`${id}-error`} role="alert" color="red" title="Assistant">
        {chat.error}
        {chat.historyState === 'error' && <UiButton id={`${id}-retry`} type="button" variant="light" mt="xs"
          display="block" onClick={() => {
            input.current?.focus()
            chat.retryHistory()
          }}>Try again</UiButton>}
      </UiAlert>}
      <form className="assistant-form" onSubmit={event => {
        event.preventDefault()
        void submit(draft)
      }}>
        <UiTextarea id={`${id}-input`} ref={input} label="Message" value={draft} autosize minRows={1} maxRows={5}
          enterKeyHint="send" onChange={event => setDraft(event.currentTarget.value)} onKeyDown={handleInputKeys}
          description="Replies can be wrong. Check prices, delivery and orders in QuickBite before relying on them." />
        <UiGroup id={`${id}-actions`} justify="flex-end" gap="sm">
          {chat.sending && <UiButton id={`${id}-stop`} type="button" variant="default" onClick={() => {
            input.current?.focus()
            chat.stop()
          }}>Stop</UiButton>}
          <UiButton id={`${id}-send`} type="submit" disabled={!canSend}>Send</UiButton>
        </UiGroup>
      </form>
    </dialog>
  )
}

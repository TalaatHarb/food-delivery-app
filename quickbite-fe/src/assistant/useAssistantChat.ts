import { useEffect, useRef, useState } from 'react'
import { fetchHistory, RejectedError, streamReply, type CartProposal, type ChatRole, type SavedMessage } from './assistantApi'

export type ChatEntry = {
  key: string
  role: ChatRole
  content: string
  state: 'streaming' | 'complete' | 'incomplete' | 'failed'
  flagged: boolean
  createdAt: string
  /** Name of the tool the assistant is using right now. */
  activeTool?: string
  cartProposals?: CartProposal[]
}

const MAX_GUEST_MESSAGES = 200
let entryCount = 0

function fromSaved(message: SavedMessage): ChatEntry {
  return {
    key: `saved-${message.id}`,
    role: message.role,
    content: message.content,
    state: message.status === 'COMPLETE' ? 'complete' : message.status === 'FAILED' ? 'failed' : 'incomplete',
    flagged: message.flagged,
    createdAt: message.createdAt,
  }
}

function newEntry(role: ChatRole, content: string, state: ChatEntry['state']): ChatEntry {
  entryCount += 1
  return { key: `new-${entryCount}`, role, content, state, flagged: false, createdAt: new Date().toISOString() }
}

function errorText(reason: unknown) {
  if (reason instanceof TypeError) return 'Could not reach the assistant. Check your connection and try again.'
  return reason instanceof Error ? reason.message : 'Something went wrong. Please try again.'
}

/**
 * Holds one user's conversation. Signed-in users (with a token) continue the conversation stored on the server;
 * a guest's conversation lives only here. Remount the component using this hook when the user changes.
 */
export function useAssistantChat(token: string | null) {
  const signedIn = token !== null
  const [entries, setEntries] = useState<ChatEntry[]>([])
  const [historyState, setHistoryState] = useState<'loading' | 'ready' | 'error'>(signedIn ? 'loading' : 'ready')
  const [nextBefore, setNextBefore] = useState<number | null>(null)
  const [loadingOlder, setLoadingOlder] = useState(false)
  const [sending, setSending] = useState(false)
  const [announce, setAnnounce] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [reload, setReload] = useState(0)
  const latestToken = useRef(token)
  const reply = useRef<AbortController | null>(null)
  const older = useRef<AbortController | null>(null)

  // Token renewal must not reload the conversation, so requests read the latest token from a ref.
  useEffect(() => {
    latestToken.current = token
  }, [token])

  useEffect(() => {
    const currentToken = latestToken.current
    if (!signedIn || currentToken === null) return
    const controller = new AbortController()
    fetchHistory(currentToken, null, controller.signal).then(page => {
      if (controller.signal.aborted) return
      setEntries(page.messages.map(fromSaved))
      setNextBefore(page.nextBefore)
      setHistoryState('ready')
    }).catch((reason: unknown) => {
      if (controller.signal.aborted) return
      setError(errorText(reason))
      setHistoryState('error')
    })
    return () => controller.abort()
  }, [signedIn, reload])

  useEffect(() => () => {
    reply.current?.abort()
    older.current?.abort()
  }, [])

  function retryHistory() {
    setError(null)
    setHistoryState('loading')
    setReload(value => value + 1)
  }

  async function loadOlder() {
    const currentToken = latestToken.current
    if (nextBefore === null || currentToken === null || loadingOlder || sending) return
    const controller = new AbortController()
    older.current = controller
    setAnnounce(false)
    setLoadingOlder(true)
    setError(null)
    try {
      const page = await fetchHistory(currentToken, nextBefore, controller.signal)
      setEntries(current => [...page.messages.map(fromSaved), ...current])
      setNextBefore(page.nextBefore)
    } catch (reason) {
      if (!controller.signal.aborted) setError(errorText(reason))
    }
    setLoadingOlder(false)
  }

  /** Resolves to false when the message was not accepted and the user should be able to send it again. */
  async function send(text: string): Promise<boolean> {
    if (reply.current || historyState !== 'ready') return false
    const controller = new AbortController()
    reply.current = controller
    const question = newEntry('user', text, 'complete')
    const answer = newEntry('assistant', '', 'streaming')
    const earlier = signedIn ? [] : entries.filter(entry => !entry.flagged && entry.content.trim() !== '')
    const submitted = [...earlier, question].slice(-MAX_GUEST_MESSAGES)
      .map(({ role, content }) => ({ role, content }))
    let content = ''
    let accepted = true
    let proposals: CartProposal[] = []

    function settle(state: ChatEntry['state']) {
      setEntries(current => content || proposals.length
        ? current.map(entry => entry.key === answer.key ? { ...entry, content, state, activeTool: undefined } : entry)
        : current.filter(entry => entry.key !== answer.key))
    }

    setAnnounce(true)
    setSending(true)
    setError(null)
    setEntries(current => [...current, question, answer])
    try {
      for await (const event of streamReply(latestToken.current, submitted, controller.signal)) {
        if (event.kind === 'cart') {
          // A repeated proposal for the same dish replaces the earlier one.
          proposals = [...proposals.filter(other => other.item.id !== event.proposal.item.id), event.proposal]
        }
        if (event.kind === 'text') content += event.text
        const received = content
        const cartProposals = proposals
        const activeTool = event.kind === 'tool' ? event.name : undefined
        setEntries(current => current.map(entry =>
          entry.key === answer.key ? { ...entry, content: received, activeTool, cartProposals } : entry))
      }
      settle('complete')
    } catch (reason) {
      if (controller.signal.aborted) settle('incomplete')
      else if (reason instanceof RejectedError) {
        accepted = reason.flagged
        setEntries(current => current
          .filter(entry => entry.key !== answer.key && (reason.flagged || entry.key !== question.key))
          .map(entry => entry.key === question.key ? { ...entry, flagged: true } : entry))
        if (!reason.flagged) setError(reason.message)
      } else {
        settle('failed')
        setError(errorText(reason))
      }
    }
    reply.current = null
    setSending(false)
    return accepted
  }

  return {
    entries, historyState, hasOlder: nextBefore !== null, loadingOlder, sending, announce, error,
    retryHistory, loadOlder, send, stop: () => reply.current?.abort(),
  }
}

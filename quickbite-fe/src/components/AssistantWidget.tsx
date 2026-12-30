import { useRef, useState } from 'react'
import { useAuth } from 'react-oidc-context'
import { useFeatureFlags } from '../features/FeatureFlags'
import type { AssistantPanel } from './AssistantPanel'
import { UiActionIcon, UiAlert } from './ui'
import { useElementId } from './useElementId'

/** Floating button that opens the AI assistant; rendered only while the AI_ASSISTANT flag is on. */
export function AssistantWidget({ id: providedId }: { id?: string }) {
  const id = useElementId(providedId)
  const { flags } = useFeatureFlags()
  const auth = useAuth()
  const restoringSession = auth.isLoading && !auth.activeNavigator
  if (!flags.AI_ASSISTANT || restoringSession) return null
  const user = auth.isAuthenticated ? auth.user : null
  return <AssistantLauncher key={user?.profile.sub ?? 'guest'} id={id} token={user?.access_token ?? null} />
}

function AssistantLauncher({ id, token }: { id: string, token: string | null }) {
  const [Panel, setPanel] = useState<typeof AssistantPanel | null>(null)
  const [opened, setOpened] = useState(false)
  const [loading, setLoading] = useState(false)
  const [failed, setFailed] = useState(false)
  const launcher = useRef<HTMLButtonElement>(null)

  async function open() {
    setFailed(false)
    if (!Panel) {
      setLoading(true)
      try {
        const module = await import('./AssistantPanel')
        setPanel(() => module.AssistantPanel)
      } catch (reason) {
        console.error('Unable to load the assistant', reason)
        setLoading(false)
        setFailed(true)
        return
      }
      setLoading(false)
    }
    setOpened(true)
  }

  function close() {
    setOpened(false)
    launcher.current?.focus()
  }

  return <>
    {failed && <UiAlert id={`${id}-error`} className="assistant-load-error" role="alert" color="red" title="Assistant">
      The assistant could not be loaded. Check your connection, reload the page and try again.
    </UiAlert>}
    <UiActionIcon id={`${id}-launcher`} ref={launcher} className="assistant-launcher" type="button" variant="filled"
      size={56} radius="xl" loading={loading} aria-label="AI assistant" aria-haspopup="dialog" aria-expanded={opened}
      onClick={() => opened ? close() : void open()}>
      <svg viewBox="0 0 24 24" width="28" height="28" fill="none" stroke="currentColor" strokeWidth="2"
        strokeLinejoin="round" strokeLinecap="round" aria-hidden="true">
        <path d="M4 5h16v11H11l-5 4v-4H4z" />
        <path d="M8 9h8M8 12h5" />
      </svg>
    </UiActionIcon>
    {Panel && <Panel id={`${id}-panel`} token={token} opened={opened} onClose={close} />}
  </>
}

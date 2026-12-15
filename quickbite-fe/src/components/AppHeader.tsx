import { isMantineColorScheme, useMantineColorScheme } from '@mantine/core'
import { Link } from 'react-router-dom'
import { useState } from 'react'
import { useAuth } from 'react-oidc-context'
import { UiNativeSelect } from './form-controls'
import { UiAlert, UiButton } from './ui'
import { useElementId } from './useElementId'
import { useCart } from '../cart/CartContext'

export function AppHeader({ id: providedId }: { id?: string }) {
  const id = useElementId(providedId)
  const { colorScheme, setColorScheme } = useMantineColorScheme()
  const { itemCount } = useCart()
  const auth = useAuth()
  const [error, setError] = useState<string | null>(null)

  async function changeSession() {
    setError(null)
    try {
      if (auth.isAuthenticated) await auth.signoutRedirect()
      else {
        sessionStorage.setItem('quickbite.oidc-return-to', window.location.pathname)
        await auth.signinRedirect()
      }
    } catch (reason) {
      console.error('Unable to change sign-in session', reason)
      setError('Unable to change sign-in session. Please try again.')
    }
  }

  return (
    <header id={id} className="header">
      <Link id={`${id}-brand`} className="brand" to="/">QuickBite</Link>
      <div className="header-actions">
      <Link id={`${id}-cart`} className="header-cart-link" to="/cart">
        Cart{itemCount > 0 ? ` (${itemCount})` : ''}
      </Link>
      {!auth.isLoading && (
        <div className="header-account">
          {auth.isAuthenticated && <span>{auth.user?.profile.name || auth.user?.profile.preferred_username || 'Signed in'}</span>}
          <UiButton id={`${id}-session`} type="button" variant="light" onClick={() => void changeSession()}>
            {auth.isAuthenticated ? 'Sign out' : 'Sign in'}
          </UiButton>
        </div>
      )}
      <UiNativeSelect
        id={`${id}-theme`}
        className="theme-select"
        label="Theme"
        value={colorScheme}
        data={[
          { value: 'auto', label: 'System' },
          { value: 'light', label: 'Light' },
          { value: 'dark', label: 'Dark' },
        ]}
        onChange={(event) => {
          const value = event.currentTarget.value
          if (!isMantineColorScheme(value)) {
            throw new Error(`Invalid color scheme: ${value}`)
          }
          setColorScheme(value)
        }}
      />
      </div>
      {error && <UiAlert className="header-error" color="red" role="alert" title="Sign-in unavailable">{error}</UiAlert>}
    </header>
  )
}

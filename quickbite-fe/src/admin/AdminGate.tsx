import type { ReactNode } from 'react'
import { useAuth } from 'react-oidc-context'
import { hasRealmRole } from '../auth/roles'
import { UiAlert, UiStack, UiText, UiTitle } from '../components/ui'

/** Renders the children with the signed-in administrator's token; otherwise explains why access is blocked. */
export function AdminGate({ children }: { children: (token: string) => ReactNode }) {
  const auth = useAuth()
  const token = auth.user?.access_token
  if (auth.isLoading) return <p role="status">Checking administrator access...</p>
  if (auth.error) return <UiAlert role="alert" color="red" title="Sign-in unavailable">{auth.error.message}</UiAlert>
  if (!auth.isAuthenticated || !token || !hasRealmRole(token, 'ADMIN')) {
    return <UiStack><UiTitle order={1}>Administrator access required</UiTitle>
      <UiText>Sign in with an account assigned the ADMIN realm role to use this page.</UiText></UiStack>
  }
  return <>{children(token)}</>
}

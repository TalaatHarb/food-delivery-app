import type { AuthProviderProps } from 'react-oidc-context'

const authority = import.meta.env.VITE_OIDC_AUTHORITY ??
  'https://quickbite-uaa.talaatharb.net/realms/quickbite'
const callbackUri = import.meta.env.VITE_OIDC_REDIRECT_URI ??
  `${window.location.origin}/checkout`

export const oidcConfig: AuthProviderProps = {
  authority,
  client_id: import.meta.env.VITE_OIDC_CLIENT_ID ?? 'quickbite-web',
  redirect_uri: callbackUri,
  post_logout_redirect_uri: import.meta.env.VITE_OIDC_POST_LOGOUT_REDIRECT_URI ??
    window.location.origin,
  response_type: 'code',
  scope: 'openid profile email',
  onSigninCallback: () => {
    const returnTo = sessionStorage.getItem('quickbite.oidc-return-to')
    sessionStorage.removeItem('quickbite.oidc-return-to')
    const path = returnTo?.startsWith('/') && !returnTo.startsWith('//')
      ? returnTo
      : window.location.pathname
    if (path !== window.location.pathname) window.location.replace(path)
    else window.history.replaceState({}, document.title, path)
  },
}

import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import { createTheme, MantineProvider } from '@mantine/core'
import { AuthProvider } from 'react-oidc-context'
import '@mantine/core/styles.css'
import './index.css'
import App from './App.tsx'
import { oidcConfig } from './auth/oidc'
import { CartProvider } from './cart/CartContext'
import { FeatureFlagsProvider } from './features/FeatureFlags'

const theme = createTheme({
  primaryColor: 'orange',
  primaryShade: 8,
  fontFamily: "system-ui, -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif",
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <MantineProvider theme={theme} defaultColorScheme="auto">
      <AuthProvider {...oidcConfig}>
        <FeatureFlagsProvider>
          <CartProvider>
            <BrowserRouter basename={import.meta.env.BASE_URL}>
              <App />
            </BrowserRouter>
          </CartProvider>
        </FeatureFlagsProvider>
      </AuthProvider>
    </MantineProvider>
  </StrictMode>,
)

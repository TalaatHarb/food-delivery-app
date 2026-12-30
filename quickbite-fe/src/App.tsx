import { lazy, Suspense } from 'react'
import { Route, Routes } from 'react-router-dom'
import { AppFooter } from './components/AppFooter'
import { AppHeader } from './components/AppHeader'
import { AppSidebar } from './components/AppSidebar'
import { AssistantWidget } from './components/AssistantWidget'
import { HomePage } from './pages/HomePage'
import { NotFoundPage } from './pages/NotFoundPage'
import { RestaurantsPage } from './pages/RestaurantsPage'
import { RestaurantPage } from './pages/RestaurantPage'
import { CartPage } from './pages/CartPage'
import { CheckoutPage } from './pages/CheckoutPage'
import { OrderConfirmationPage } from './pages/OrderConfirmationPage'
import { OrdersPage } from './pages/OrdersPage'
import { AccountPage } from './pages/AccountPage'
import './App.css'

const ComponentsReferencePage = import.meta.env.DEV
  ? lazy(() => import('./pages/ComponentsReferencePage'))
  : null
const AdminOrdersPage = lazy(() => import('./pages/AdminOrdersPage'))
const AdminFeaturesPage = lazy(() => import('./pages/AdminFeaturesPage'))
const AdminAssistantPage = lazy(() => import('./pages/AdminAssistantPage'))

function App() {
  return (
    <div className="app">
      <AppHeader id="app-header" />
      <div className="app-body">
        <AppSidebar id="app-sidebar" />
        <main className="content">
          <Routes>
            <Route path="/" element={<HomePage />} />
            <Route path="/restaurants" element={<RestaurantsPage />} />
            <Route path="/restaurants/:id" element={<RestaurantPage />} />
            <Route path="/cart" element={<CartPage />} />
            <Route path="/checkout" element={<CheckoutPage />} />
            <Route path="/account" element={<AccountPage />} />
            <Route path="/orders" element={<OrdersPage />} />
            <Route path="/orders/:id" element={<OrderConfirmationPage />} />
            <Route path="/admin/orders" element={<Suspense fallback={<p role="status">Loading admin dashboard...</p>}>
              <AdminOrdersPage />
            </Suspense>} />
            <Route path="/admin/features" element={<Suspense fallback={<p role="status">Loading feature flags...</p>}>
              <AdminFeaturesPage />
            </Suspense>} />
            <Route path="/admin/assistant" element={<Suspense fallback={<p role="status">Loading assistant settings...</p>}>
              <AdminAssistantPage />
            </Suspense>} />
            {ComponentsReferencePage && (
              <Route
                path="/dev/components"
                element={
                  <Suspense fallback={<p>Loading component reference...</p>}>
                    <ComponentsReferencePage />
                  </Suspense>
                }
              />
            )}
            <Route path="*" element={<NotFoundPage />} />
          </Routes>
        </main>
      </div>
      <AppFooter id="app-footer" />
      <AssistantWidget id="assistant" />
    </div>
  )
}

export default App

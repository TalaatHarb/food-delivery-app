import { NavLink } from 'react-router-dom'
import { useElementId } from './useElementId'
import { useAuth } from 'react-oidc-context'
import { hasRealmRole } from '../auth/roles'

export function AppSidebar({ id: providedId }: { id?: string }) {
  const id = useElementId(providedId)
  const auth = useAuth()
  return (
    <nav id={id} className="sidebar" aria-label="Main navigation">
      <NavLink id={`${id}-home`} className="sidebar-link" to="/" end>Home</NavLink>
      <NavLink id={`${id}-restaurants`} className="sidebar-link" to="/restaurants">Restaurants</NavLink>
      <NavLink id={`${id}-cart`} className="sidebar-link" to="/cart">Cart</NavLink>
      <NavLink id={`${id}-orders`} className="sidebar-link" to="/orders">My orders</NavLink>
      <NavLink id={`${id}-account`} className="sidebar-link" to="/account">My account</NavLink>
      {hasRealmRole(auth.user?.access_token, 'ADMIN') && <>
        <NavLink id={`${id}-admin`} className="sidebar-link" to="/admin/orders">Admin dashboard</NavLink>
        <NavLink id={`${id}-admin-features`} className="sidebar-link" to="/admin/features">Feature flags</NavLink>
        <NavLink id={`${id}-admin-assistant`} className="sidebar-link" to="/admin/assistant">AI assistant</NavLink>
      </>}
    </nav>
  )
}

import { NavLink } from 'react-router-dom'
import { useElementId } from './useElementId'

export function AppSidebar({ id: providedId }: { id?: string }) {
  const id = useElementId(providedId)
  return (
    <nav id={id} className="sidebar" aria-label="Main navigation">
      <NavLink id={`${id}-home`} className="sidebar-link" to="/" end>Home</NavLink>
      <NavLink id={`${id}-restaurants`} className="sidebar-link" to="/restaurants">Restaurants</NavLink>
      <NavLink id={`${id}-cart`} className="sidebar-link" to="/cart">Cart</NavLink>
      <NavLink id={`${id}-orders`} className="sidebar-link" to="/orders">My orders</NavLink>
      <NavLink id={`${id}-account`} className="sidebar-link" to="/account">My account</NavLink>
    </nav>
  )
}

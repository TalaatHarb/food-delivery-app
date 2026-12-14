import { isMantineColorScheme, useMantineColorScheme } from '@mantine/core'
import { Link } from 'react-router-dom'
import { UiNativeSelect } from './form-controls'
import { useElementId } from './useElementId'
import { useCart } from '../cart/CartContext'

export function AppHeader({ id: providedId }: { id?: string }) {
  const id = useElementId(providedId)
  const { colorScheme, setColorScheme } = useMantineColorScheme()
  const { itemCount } = useCart()

  return (
    <header id={id} className="header">
      <Link id={`${id}-brand`} className="brand" to="/">QuickBite</Link>
      <Link id={`${id}-cart`} className="header-cart-link" to="/cart">
        Cart{itemCount > 0 ? ` (${itemCount})` : ''}
      </Link>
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
    </header>
  )
}

import { useElementId } from './useElementId'

export function AppFooter({ id: providedId }: { id?: string }) {
  const id = useElementId(providedId)
  return (
    <footer id={id} className="footer">
      <div id={`${id}-content`} className="footer-content">QuickBite</div>
    </footer>
  )
}

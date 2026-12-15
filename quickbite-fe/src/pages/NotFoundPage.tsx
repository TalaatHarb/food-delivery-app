import { Link } from 'react-router-dom'
import { UiButton } from '../components/ui'

export function NotFoundPage() {
  return (
    <section className="hero" aria-labelledby="not-found-heading">
      <p className="eyebrow">404</p>
      <h1 id="not-found-heading" className="hero-title">Page not found.</h1>
      <p className="description">The page you are looking for does not exist.</p>
      <UiButton id="not-found-home" component={Link} to="/" variant="light" size="md" className="cta-button">
        Back to home
      </UiButton>
    </section>
  )
}

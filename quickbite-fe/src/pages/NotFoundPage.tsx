import { Link } from 'react-router-dom'

export function NotFoundPage() {
  return (
    <section>
      <p className="eyebrow">404</p>
      <h1>Page not found.</h1>
      <p className="description">The page you are looking for does not exist.</p>
      <Link className="home-link" to="/">Back to home</Link>
    </section>
  )
}

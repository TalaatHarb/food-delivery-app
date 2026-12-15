import { Link } from 'react-router-dom'
import { UiButton } from '../components/ui'

export function HomePage() {
  return (
    <section className="hero" aria-labelledby="home-heading">
      <p className="eyebrow">Welcome to QuickBite</p>
      <h1 id="home-heading" className="hero-title">Food delivery, made simple.</h1>
      <p className="description">Your next great meal starts here.</p>
      <UiButton id="home-browse" component={Link} to="/restaurants" size="md" className="cta-button">
        Browse restaurants
      </UiButton>
      <section aria-labelledby="home-steps-heading">
        <h2 id="home-steps-heading" className="eyebrow">How it works</h2>
        <ol className="how-it-works">
          <li><strong>Choose a restaurant</strong><span>Search the catalog and open a menu.</span></li>
          <li><strong>Build your cart</strong><span>Add dishes from one restaurant and adjust quantities.</span></li>
          <li><strong>Check out and track</strong><span>Sign in, pay cash on delivery and follow your order status.</span></li>
        </ol>
      </section>
    </section>
  )
}

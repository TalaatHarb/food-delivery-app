# QuickBite frontend

```sh
npm install
npm run dev
```

Run `npm run lint` and `npm run build` to validate changes. Use `npm run preview` to serve the production build locally.

Routes are defined in `src/App.tsx`. Add pages there as the application grows. Production hosting must serve `index.html` for client-side routes, including direct requests and refreshes.

The public `/restaurants` page uses `GET /api/restaurants` and links to `/restaurants/:id`, which uses `GET /api/restaurants/{id}` for restaurant details and a browse-only menu. Sample menus, prices, hours, and delivery estimates are labeled as illustrative. Missing or broken images show placeholders; ordering is not implemented. Start the backend on port 8080 for development or preview; Vite proxies `/api/` requests to it. In Kubernetes, ingress routes the `/api` prefix to the backend. Other deployments must provide equivalent same-origin routing; the standalone frontend container does not proxy the API.

In the development server, open `/dev/components` directly for Mantine component and responsive layout examples. The route and its examples are excluded from production builds; it is not linked in the application.

The theme follows the device setting by default. The header's Theme control can select light, dark, or system; Mantine saves the preference locally in the browser.

The production build includes a web app manifest and service worker. It can be installed and its app shell is available offline after the first visit. Service workers require HTTPS or localhost; they are not enabled in the development server. Test PWA behavior using the production build and preview server.

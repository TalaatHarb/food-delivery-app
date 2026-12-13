# QuickBite frontend

```sh
npm install
npm run dev
```

Run `npm run lint` and `npm run build` to validate changes. Use `npm run preview` to serve the production build locally.

Routes are defined in `src/App.tsx`. Add pages there as the application grows. Production hosting must serve `index.html` for client-side routes, including direct requests and refreshes.

In the development server, open `/dev/components` directly for Mantine component and responsive layout examples. The route and its examples are excluded from production builds; it is not linked in the application.

The theme follows the device setting by default. The header's Theme control can select light, dark, or system; Mantine saves the preference locally in the browser.

The production build includes a web app manifest and service worker. It can be installed and its app shell is available offline after the first visit. Service workers require HTTPS or localhost; they are not enabled in the development server. Test PWA behavior using the production build and preview server.

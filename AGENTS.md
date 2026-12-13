# QuickBite development guide

## Project context

- Read [the product idea](docs/idea.md) for the intended journeys, business rules, and quality concerns. It describes goals, not necessarily implemented behavior.
- `quickbite-fe` is a React, TypeScript, Vite, React Router, Mantine, and PWA frontend.
- `quickbite-be` is a Java 25, Maven, Spring Boot, and Spring Modulith backend. It currently contains only the application bootstrap and context test.
- `quickbite-bdd` contains Playwright-BDD end-to-end tests. See its README for setup and execution.
- Keep changes focused. Do not assume APIs, database schemas, authentication, payment flows, or infrastructure exist until verified in the code.

## Behavior-first feature workflow

1. Before implementing a feature, review the product idea and existing behavior. Define the user-visible behavior and concrete acceptance criteria, including relevant failure and boundary cases; clarify unresolved requirements.
2. Express the criteria as executable tests before implementation. Use end-to-end scenarios for appropriate user journeys, unit tests for focused rules, and integration tests for relevant component or service boundaries. Choose the levels that fit the change rather than duplicating every assertion at every level.
3. Run the new tests and confirm they fail for the intended missing behavior. If missing code prevents a test from compiling or running, distinguish that from an environment or test setup failure.
4. Implement the feature to make the tests pass, then refactor while keeping them green. Run the relevant existing tests and checks, and update directly related documentation.
5. Keep tests independent of real customer data and production services. Do not invent API contracts or present simulated success as implemented behavior.

## Frontend workflow

1. Review the existing routes, pages, shared components, and product requirements before implementing a screen. Put route-level components in `quickbite-fe/src/pages` and register routes in `quickbite-fe/src/App.tsx`.
2. Start the frontend from `quickbite-fe` with `npm install` and `npm run dev`. Open `/dev/components` directly for working Mantine examples and the responsive grid pattern. This route is development-only, has no menu link, and must remain excluded from production.
3. Use application components in `src/components` that wrap Mantine components; do not use Mantine UI components directly in pages. Reuse an existing wrapper or create one when needed, retaining its useful props, accessibility, and keyboard behavior. Configure the shared theme in `src/main.tsx`. Add reusable examples to the reference page when introducing a new pattern; keep examples illustrative and independent of real customer data or services.
4. Design mobile-first. Use a constrained content width, flexible spacing, and responsive grid wrappers. Check the reference page's one-, two-, and three-column example. Avoid fixed widths that cause horizontal page overflow and verify long content and zoomed text.
5. Use semantic landmarks and headings, visible input labels, clear validation and error messages, keyboard-operable controls, visible focus, and appropriate touch target sizes. Check loading, empty, error, disabled, and success states when relevant. Do not rely on color alone to convey status.
6. Connect real features only to verified API contracts. Handle loading, failures, retries, and duplicate submissions explicitly; never present sample data or simulated success as real behavior.
7. Run `npm run lint` and `npm run build`. Check affected pages on narrow and wide screens and exercise keyboard and interactive behavior. For PWA or routing changes, test the production build with `npm run preview`, including direct route loads, service worker behavior, and offline app-shell loading after a first visit. Production hosting must serve `index.html` for client-side routes.

## End-to-end tests

Application components must accept an `id` and generate a unique default when omitted. Supply stable, descriptive IDs at call sites targeted by tests; do not rely on generated IDs remaining unchanged after layout changes. Derive child IDs from the component instance ID and use distinct IDs for repeated instances. Preserve label and ARIA relationships.

1. Write Gherkin scenarios in `quickbite-bdd/features` for accepted behavior before implementing it where end-to-end coverage is appropriate. Keep steps in `scenarios`, UI locators and actions in `pages`, reusable fixtures and assertions in `common`, and scenario setup in `hooks`.
2. Keep scenarios isolated and independent of real customer data or production services. Use Playwright's built-in waiting and accessible locators where possible.
3. Follow `quickbite-bdd/README.md` to install dependencies and Chromium, then run `npm run typecheck` and `npm test` from `quickbite-bdd`. Tests start the frontend development server and cover desktop and mobile viewports.

## Backend workflow

1. Start from the business rule and affected user journey in `docs/idea.md`; inspect the existing backend and dependencies before selecting an approach. Keep business behavior on the server rather than trusting client-provided totals or state.
2. Organize new functionality into cohesive domain packages under `net.talaatharb.quickbite`, respecting Spring Modulith boundaries. Keep web endpoints, application logic, and persistence responsibilities clear. Expose deliberate interfaces between modules rather than depending on another module's internal classes.
3. Define and validate API inputs and outputs, return meaningful errors, and document API changes. Apply authorization at server boundaries as security is introduced; do not assume the current project already provides it.
4. Protect order and payment consistency using appropriate transactions, concurrency controls, and idempotency when implementing those flows. Treat external services as unreliable; handle timeouts and failures explicitly, avoid logging secrets or sensitive customer data, and never store credentials in source.
5. Add focused tests for new behavior and relevant failure or boundary cases. Use Spring Boot and Modulith test support already declared in the Maven project where appropriate; do not depend on production services in tests.
6. From `quickbite-be`, run `.\mvnw.cmd test` on Windows (or `./mvnw test` on Unix-like systems). Use targeted tests during development, then run the relevant broader checks when integration changes require them.

## Infrastructure workflow

- Follow `infrastructure/README.md` for image builds and Kubernetes deployment. Render manifests with `kubectl kustomize infrastructure/k8s` before deployment.
- Keep secrets outside source control. Do not deploy to a cluster without explicit authorization.
- Keycloak provisioning is not application authentication. Keep the backend internal until issuer/audience validation and server-side authorization are implemented.
- Preserve SPA routing, PWA cache behavior, and the exclusion of development pages when changing the frontend container.

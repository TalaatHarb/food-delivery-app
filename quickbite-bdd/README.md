# QuickBite BDD end-to-end tests

These tests use Gherkin features, Playwright-BDD, and the Playwright test runner. They exercise the frontend with isolated mocked restaurant API responses; no backend or production services are required.

For a separate read-only BDD check against the local H2 backend and object
store, follow the [local development guide](../infrastructure/local/README.md)
and run `npm run test:local`. It does not test authentication or checkout.

## Setup and run

Install the frontend dependencies first from `quickbite-fe`:

```sh
npm ci
```

Then from `quickbite-bdd`:

```sh
npm ci
npx playwright install chromium
npm run typecheck
npm test
```

The test runner starts and stops the frontend development server on `127.0.0.1:5189`. The port must be free. Tests run in isolated Chromium contexts at desktop and mobile sizes. They include the development-only component reference, so they do not run against a production build.

Use `npm run test:headed` to watch the tests, `npm test -- --project=desktop` to run one project, or `npm run report` to view the HTML report. Reports, failure screenshots, traces, and generated test files are ignored by Git.

## Structure

- `features/`: readable Gherkin scenarios.
- `scenarios/`: step definitions connecting scenarios to page objects.
- `pages/`: page objects and UI locators.
- `common/`: shared fixtures and assertions.
- `hooks/`: per-scenario setup. Playwright creates a fresh browser context for each scenario.

Define acceptance criteria first and add scenarios for appropriate user journeys before implementing the behavior. Confirm new scenarios fail for the intended reason, then implement the feature and rerun them. Keep page interactions in page objects and avoid sharing mutable state between scenarios.

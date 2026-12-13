import { defineConfig, devices } from '@playwright/test'
import { defineBddConfig } from 'playwright-bdd'
import { resolve } from 'node:path'

const testDir = defineBddConfig({
  features: 'features/**/*.feature',
  steps: ['common/fixtures.ts', 'scenarios/**/*.ts', 'hooks/**/*.ts'],
})

export default defineConfig({
  testDir,
  fullyParallel: true,
  forbidOnly: Boolean(process.env.CI),
  retries: process.env.CI ? 1 : 0,
  workers: 2,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: 'http://127.0.0.1:5189',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'desktop', use: { ...devices['Desktop Chrome'], viewport: { width: 1280, height: 800 } } },
    { name: 'mobile', use: { ...devices['Pixel 7'], browserName: 'chromium' } },
  ],
  webServer: {
    command: 'npm run dev -- --host 127.0.0.1 --port 5189 --strictPort',
    cwd: resolve(__dirname, '..', 'quickbite-fe'),
    url: 'http://127.0.0.1:5189/',
    reuseExistingServer: false,
    timeout: 60_000,
  },
})

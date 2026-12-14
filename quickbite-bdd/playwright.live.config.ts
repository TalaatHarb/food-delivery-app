import { defineConfig } from '@playwright/test'
import { defineBddConfig } from 'playwright-bdd'
import base from './playwright.config'

const testDir = defineBddConfig({
  features: 'live-features/**/*.feature',
  steps: ['common/fixtures.ts', 'live-scenarios/**/*.ts', 'hooks/**/*.ts'],
  outputDir: '.features-gen-live',
})

export default defineConfig(base, { testDir })

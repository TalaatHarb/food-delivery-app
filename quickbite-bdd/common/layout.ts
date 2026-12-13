import { expect, type Locator, type Page } from '@playwright/test'

export async function expectResponsiveFields(page: Page, first: Locator, second: Locator) {
  await expect(first).toBeVisible()
  await expect(second).toBeVisible()

  const firstBox = await first.boundingBox()
  const secondBox = await second.boundingBox()
  const viewport = page.viewportSize()
  if (!firstBox || !secondBox || !viewport) {
    throw new Error('Cannot measure form fields or viewport')
  }

  if (viewport.width >= 768) {
    expect(Math.abs(firstBox.y - secondBox.y)).toBeLessThanOrEqual(1)
    expect(secondBox.x).toBeGreaterThan(firstBox.x)
  } else {
    expect(secondBox.y).toBeGreaterThanOrEqual(firstBox.y + firstBox.height)
  }

  const pageWidth = await page.evaluate(() => document.documentElement.scrollWidth)
  expect(pageWidth).toBeLessThanOrEqual(viewport.width)
}

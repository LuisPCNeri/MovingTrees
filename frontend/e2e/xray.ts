import type { TestInfo } from '@playwright/test'

export function cover(testInfo: TestInfo, ...requirements: string[]) {
  testInfo.annotations.push({
    type: 'requirements',
    description: requirements.join(','),
  })
}

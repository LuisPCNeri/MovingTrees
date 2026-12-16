import { mkdir, writeFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import type { Reporter, TestCase, TestModule } from 'vitest/node'

const storyKeys = new Set(
  Array.from({ length: 23 }, (_, index) => `MT-${index + 29}`),
)

function escapeXml(value: string): string {
  return value
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&apos;')
}

function errorText(error: unknown): string {
  if (error instanceof Error) return error.stack ?? error.message
  return String(error)
}

function renderTestCase(testCase: TestCase): string {
  const result = testCase.result()
  const duration = (testCase.diagnostic()?.duration ?? 0) / 1000
  const attributes =
    `name="${escapeXml(testCase.fullName)}" ` +
    `classname="${escapeXml(testCase.module.relativeModuleId)}" ` +
    `time="${duration.toFixed(3)}"`
  const requirements = testCase
    .meta()
    .requirements?.filter((key) => storyKeys.has(key))
  const properties = requirements?.length
    ? `<properties><property name="requirements" value="${escapeXml(requirements.join(','))}"/></properties>`
    : ''

  if (result.state === 'failed') {
    const failure = (result.errors ?? []).map((error) => {
      const message = 'message' in error ? String(error.message ?? '') : ''
      return `<failure message="${escapeXml(message)}" type="AssertionError">${escapeXml(errorText(error))}</failure>`
    }).join('')
    return `<testcase ${attributes}>${properties}${failure}</testcase>`
  }

  if (result.state === 'skipped' || result.state === 'pending') {
    const message = result.state === 'skipped' ? result.note ?? 'skipped' : 'pending'
    return `<testcase ${attributes}>${properties}<skipped message="${escapeXml(message)}"/></testcase>`
  }

  return `<testcase ${attributes}>${properties}</testcase>`
}

export default class XrayReporter implements Reporter {
  async onTestRunEnd(testModules: ReadonlyArray<TestModule>): Promise<void> {
    const suites = testModules.map((module) => {
      const tests = [...module.children.allTests()]
      const cases = tests.map(renderTestCase).join('')
      const failures = tests.filter((test) => test.result().state === 'failed').length
      const skipped = tests.filter((test) => test.result().state === 'skipped').length
      const time = tests.reduce(
        (total, test) => total + (test.diagnostic()?.duration ?? 0),
        0,
      ) / 1000

      return `<testsuite name="${escapeXml(module.relativeModuleId)}" tests="${tests.length}" failures="${failures}" errors="0" skipped="${skipped}" time="${time.toFixed(3)}">${cases}</testsuite>`
    })
    const testCount = testModules.reduce(
      (total, module) => total + [...module.children.allTests()].length,
      0,
    )
    const failureCount = testModules.reduce(
      (total, module) =>
        total +
        [...module.children.allTests()].filter(
          (test) => test.result().state === 'failed',
        ).length,
      0,
    )
    const skippedCount = testModules.reduce(
      (total, module) =>
        total +
        [...module.children.allTests()].filter(
          (test) => test.result().state === 'skipped',
        ).length,
      0,
    )
    const report = [
      '<?xml version="1.0" encoding="UTF-8"?>',
      `<testsuites tests="${testCount}" failures="${failureCount}" errors="0" skipped="${skippedCount}">`,
      ...suites,
      '</testsuites>',
    ].join('\n')

    const output = resolve(process.cwd(), 'reports/vitest-xray.xml')
    await mkdir(resolve(process.cwd(), 'reports'), { recursive: true })
    await writeFile(output, report, 'utf8')
  }
}

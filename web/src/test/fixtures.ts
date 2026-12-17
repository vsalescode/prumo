import type { AnalysisReport, DependencyReport, VulnerabilityReport } from '../api/types'

export function dependency(overrides: Partial<DependencyReport> = {}): DependencyReport {
  return {
    coordinate: 'lodash',
    scope: 'compile',
    declaredVersion: '4.17.21',
    versionStatus: 'DECLARED',
    resolvedVersion: '4.17.21',
    latestVersion: '4.17.21',
    update: 'NONE',
    vulnerabilities: [],
    support: null,
    score: 100,
    ...overrides,
  }
}

export function vulnerability(overrides: Partial<VulnerabilityReport> = {}): VulnerabilityReport {
  return {
    id: 'GHSA-xxxx-yyyy-zzzz',
    summary: 'Falha de exemplo',
    severity: 'HIGH',
    aliases: ['CVE-2021-0001'],
    fixedIn: '1.0.1',
    fixedWithinRange: false,
    url: 'https://osv.dev/vulnerability/GHSA-xxxx-yyyy-zzzz',
    ...overrides,
  }
}

export function report(dependencies: DependencyReport[], overrides: Partial<AnalysisReport> = {}): AnalysisReport {
  return {
    id: '00000000-0000-0000-0000-000000000000',
    type: 'NPM',
    analyzedAt: '2026-12-16T14:32:00Z',
    score: 80,
    grade: 'B',
    complete: true,
    summary: { total: dependencies.length, upToDate: 0, outdated: 0, vulnerable: 0, endOfLife: 0, unknown: 0 },
    dependencies,
    warnings: [],
    ...overrides,
  }
}

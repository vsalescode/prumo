// Formato da resposta de POST /api/v1/analyses (AnalysisReport na API).

export type Ecosystem = 'MAVEN' | 'NPM'
export type VersionStatus = 'DECLARED' | 'INHERITED' | 'UNRESOLVED'
export type UpdateType = 'NONE' | 'PATCH' | 'MINOR' | 'MAJOR' | 'UNKNOWN'
export type Severity = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW' | 'UNKNOWN'

export interface VulnerabilityReport {
  id: string
  summary: string | null
  severity: Severity
  aliases: string[]
  fixedIn: string | null
  /** O intervalo declarado já aceita a versão corrigida; não entra na nota (ADR 0005). */
  fixedWithinRange: boolean
  url: string | null
}

export interface SupportReport {
  product: string
  cycle: string
  eolDate: string | null
  endOfLife: boolean
  latestInCycle: string | null
}

export interface DependencyReport {
  coordinate: string
  scope: string
  declaredVersion: string | null
  versionStatus: VersionStatus
  resolvedVersion: string | null
  latestVersion: string | null
  update: UpdateType
  /** null quando não deu para consultar o OSV.dev. */
  vulnerabilities: VulnerabilityReport[] | null
  support: SupportReport | null
  /** null quando não há informação nenhuma sobre a dependência. */
  score: number | null
}

export interface Summary {
  total: number
  upToDate: number
  outdated: number
  vulnerable: number
  endOfLife: number
  unknown: number
}

export interface AnalysisReport {
  id: string
  type: Ecosystem
  analyzedAt: string
  score: number | null
  grade: string | null
  complete: boolean
  summary: Summary
  dependencies: DependencyReport[]
  warnings: string[]
}

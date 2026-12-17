import type { AnalysisReport, DependencyReport, Severity, VulnerabilityReport } from '../api/types'

/** O pior problema de uma dependência, que define a etiqueta e a ordem na lista. */
export type Risk =
  | 'critical'
  | 'high'
  | 'medium'
  | 'end-of-life'
  | 'low'
  | 'unrated'
  | 'major'
  | 'minor'
  | 'patch'
  | 'unknown'
  | 'up-to-date'

const RISK_ORDER: Risk[] = ['critical', 'high', 'medium', 'end-of-life', 'low', 'unrated', 'major', 'minor', 'patch', 'unknown', 'up-to-date']

const SEVERITY_RISK: Record<Severity, Risk> = {
  CRITICAL: 'critical',
  HIGH: 'high',
  MEDIUM: 'medium',
  LOW: 'low',
  UNKNOWN: 'unrated',
}

/** Vulnerabilidades que entram na nota: as corrigidas dentro do intervalo ficam de fora (ADR 0005). */
export function countedVulnerabilities(dependency: DependencyReport): VulnerabilityReport[] {
  return (dependency.vulnerabilities ?? []).filter((v) => !v.fixedWithinRange)
}

export function riskOf(dependency: DependencyReport): Risk {
  const vulnerabilityRisks = countedVulnerabilities(dependency).map((v) => SEVERITY_RISK[v.severity])
  const candidates: Risk[] = [...vulnerabilityRisks]
  if (dependency.support?.endOfLife) candidates.push('end-of-life')
  if (dependency.update === 'MAJOR') candidates.push('major')
  if (dependency.update === 'MINOR') candidates.push('minor')
  if (dependency.update === 'PATCH') candidates.push('patch')
  if (dependency.score === null) candidates.push('unknown')
  if (candidates.length === 0) return 'up-to-date'
  return candidates.reduce((worst, r) => (RISK_ORDER.indexOf(r) < RISK_ORDER.indexOf(worst) ? r : worst))
}

/** Pontos que a dependência tira da própria nota (0 a 100), ou null se ela não foi avaliada. */
export function pointsLost(dependency: DependencyReport): number | null {
  return dependency.score === null ? null : 100 - dependency.score
}

// Os grupos seguem as mesmas regras do resumo que a API calcula, para as contagens baterem.
export const isVulnerable = (d: DependencyReport) => (d.vulnerabilities?.length ?? 0) > 0
export const isEndOfLife = (d: DependencyReport) => d.support?.endOfLife === true
export const isOutdated = (d: DependencyReport) => d.update === 'PATCH' || d.update === 'MINOR' || d.update === 'MAJOR'
export const isUnknown = (d: DependencyReport) => d.score === null
export const isUpToDate = (d: DependencyReport) => d.score !== null && d.update === 'NONE' && !isVulnerable(d) && !isEndOfLife(d)
/** Sem nota porque a versão vem do parent ou de um BOM, que o Prumo não baixa (ADR 0002). */
export const isInherited = (d: DependencyReport) => isUnknown(d) && d.versionStatus === 'INHERITED'

export interface Grouped {
  /** Dependências com algum problema, da mais grave para a menos grave. */
  attention: DependencyReport[]
  /** Sem nota porque a versão é herdada; ficam juntas, já que se resolvem atualizando o parent ou o BOM. */
  inherited: DependencyReport[]
  /** Sem nota por outro motivo. */
  unknown: DependencyReport[]
  upToDate: DependencyReport[]
}

export function group(dependencies: DependencyReport[]): Grouped {
  const attention = dependencies.filter((d) => !isUnknown(d) && !isUpToDate(d))
  attention.sort(byRisk)
  return {
    attention,
    inherited: dependencies.filter(isInherited).sort(byName),
    unknown: dependencies.filter((d) => isUnknown(d) && !isInherited(d)).sort(byName),
    upToDate: dependencies.filter(isUpToDate).sort(byName),
  }
}

// A gravidade vem antes dos pontos: uma crítica sempre aparece acima de uma alta, mesmo tirando menos pontos.
function byRisk(a: DependencyReport, b: DependencyReport): number {
  return (
    RISK_ORDER.indexOf(riskOf(a)) - RISK_ORDER.indexOf(riskOf(b)) ||
    (pointsLost(b) ?? 0) - (pointsLost(a) ?? 0) ||
    byName(a, b)
  )
}

function byName(a: DependencyReport, b: DependencyReport): number {
  return a.coordinate.localeCompare(b.coordinate)
}

/** De onde vêm as versões herdadas: o parent e os BOMs importados no dependencyManagement. */
export function versionSources(dependencies: DependencyReport[]): DependencyReport[] {
  return dependencies.filter((d) => d.scope === 'parent' || d.scope === 'import')
}

/** Teto aplicado à nota do projeto, se a média passou dele. */
export interface Cap {
  severity: 'CRITICAL' | 'HIGH'
  average: number
}

export function capOf(report: AnalysisReport): Cap | null {
  if (report.score === null) return null
  const scores = report.dependencies.map((d) => d.score).filter((s): s is number => s !== null)
  if (scores.length === 0) return null
  const average = Math.round(scores.reduce((sum, s) => sum + s, 0) / scores.length)
  if (average <= report.score) return null
  const severities = report.dependencies.flatMap(countedVulnerabilities).map((v) => v.severity)
  return { severity: severities.includes('CRITICAL') ? 'CRITICAL' : 'HIGH', average }
}

/** O identificador que o dev reconhece: o CVE quando existe, senão o id do OSV. */
export function displayId(vulnerability: VulnerabilityReport): string {
  return vulnerability.aliases.find((a) => a.startsWith('CVE-')) ?? vulnerability.id
}

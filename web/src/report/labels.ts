import type { DependencyReport, Ecosystem, Severity } from '../api/types'
import { countedVulnerabilities, displayId, type Risk } from './assess'

export const RISK_LABEL: Record<Risk, string> = {
  critical: 'Crítica',
  high: 'Alta',
  medium: 'Média',
  'end-of-life': 'Sem suporte',
  low: 'Baixa',
  unrated: 'Sem gravidade',
  major: 'Major',
  minor: 'Minor',
  patch: 'Patch',
  unknown: 'Sem informação',
  'up-to-date': 'Em dia',
}

export const SEVERITY_LABEL: Record<Severity, string> = {
  CRITICAL: 'crítica',
  HIGH: 'alta',
  MEDIUM: 'média',
  LOW: 'baixa',
  UNKNOWN: 'sem gravidade informada',
}

export const FILE_NAME: Record<Ecosystem, string> = { MAVEN: 'pom.xml', NPM: 'package.json' }
export const ECOSYSTEM_LABEL: Record<Ecosystem, string> = { MAVEN: 'Maven', NPM: 'npm' }

const UPDATE_REASON = { MAJOR: 'major atrasada', MINOR: 'minor atrasada', PATCH: 'patch atrasado' } as const

/** Uma linha curta com o porquê da etiqueta: o que mais pesa primeiro. */
export function reason(dependency: DependencyReport): string {
  const parts: string[] = []
  const vulnerabilities = countedVulnerabilities(dependency)
  if (vulnerabilities.length > 0) {
    const [first] = vulnerabilities
    parts.push(first.fixedIn ? `${displayId(first)}, corrige em ${first.fixedIn}` : `${displayId(first)}, sem correção publicada`)
    if (vulnerabilities.length > 1) parts.push(`mais ${vulnerabilities.length - 1}`)
  }
  if (dependency.support?.endOfLife) parts.push(`ciclo ${dependency.support.cycle} sem suporte`)
  if (dependency.update === 'MAJOR' || dependency.update === 'MINOR' || dependency.update === 'PATCH') {
    parts.push(UPDATE_REASON[dependency.update])
  }
  const sentence = parts.join(' · ')
  return sentence.charAt(0).toUpperCase() + sentence.slice(1)
}

/** Por que não deu para avaliar a dependência. */
export function unknownReason(dependency: DependencyReport): string {
  if (dependency.versionStatus === 'INHERITED') return 'Versão herdada do parent ou de um BOM, que o Prumo não baixa'
  if (dependency.versionStatus === 'UNRESOLVED') return 'A versão usa uma propriedade que não está no arquivo'
  if (dependency.vulnerabilities === null) return 'O serviço de vulnerabilidades não respondeu'
  return 'Não encontrada no registro público'
}

export function formatDate(isoDate: string): string {
  const [year, month, day] = isoDate.split('-').map(Number)
  return new Date(year, month - 1, day).toLocaleDateString('pt-BR', { day: 'numeric', month: 'short', year: 'numeric' })
}
